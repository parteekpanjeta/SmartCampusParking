(function () {
  'use strict';

  const allocateForm = document.getElementById('allocate-form');
  const allocateInput = document.getElementById('allocate-reg');
  const allocateBtn = document.getElementById('allocate-btn');
  const allocateResult = document.getElementById('allocate-result');
  const statusForm = document.getElementById('status-form');
  const statusInput = document.getElementById('status-reg');
  const statusBtn = document.getElementById('status-btn');
  const statusResult = document.getElementById('status-result');
  const activeSearch = document.getElementById('active-search');
  const activeCount = document.getElementById('active-count');
  const processBtn = document.getElementById('process-btn');

  function validate(form, input) {
    const field = input.closest('.field');
    const ok = input.value.trim().length > 0;
    field.classList.toggle('invalid', !ok);
    field.querySelector('.field-error').textContent = ok ? '' : 'Enter a vehicle number.';
    if (!ok) { input.focus(); }
    return ok;
  }
  function kv(pairs) {
    return '<dl class="kv">' + pairs.map(function (p) { return '<dt>' + UI.esc(p[0]) + '</dt><dd>' + p[1] + '</dd>'; }).join('') + '</dl>';
  }
  function card(kind, html) { return '<div class="result-card ' + kind + '">' + html + '</div>'; }

  // ------------------------------------------------------------ currently parked
  let activeRows = [];
  const activeTable = UI.dataTable({
    container: document.getElementById('active-table'),
    emptyTitle: 'No vehicles are parked',
    emptyText: 'Allocated vehicles will appear here.',
    columns: [
      { label: 'Vehicle', sort: function (r) { return r.registrationNo; }, render: function (r) { return '<strong class="mono">' + UI.esc(r.registrationNo) + '</strong>'; } },
      { label: 'Owner', sort: function (r) { return (r.ownerName || '').toLowerCase(); }, render: function (r) { return UI.esc(r.ownerName) + ' ' + UI.ownerBadge(r.ownerType); } },
      { label: 'Category', render: function (r) { return UI.typeBadge(r.vehicleType, r.vehicleTypeLabel); } },
      { label: 'Slot', sort: function (r) { return r.slotNumber; }, render: function (r) { return '<span class="badge badge-blue plain">' + UI.esc(r.slotNumber) + '</span>'; } },
      { label: 'Since', sort: function (r) { return r.entryTime; }, render: function (r) { return UI.esc(UI.fmtDateTime(r.entryTime)); } },
      { label: 'Duration', sort: function (r) { return r.durationMinutes; }, render: function (r) { return UI.esc(UI.fmtDuration(r.durationMinutes)); } },
      { label: 'Actions', className: 'actions', render: function () { return '<button type="button" class="btn btn-danger btn-sm" data-action="release">Release</button>'; } }
    ],
    onAction: function (action, row, btn) {
      if (action === 'release') { release(row.registrationNo, btn); }
    }
  });

  function renderActive() {
    const q = activeSearch.value.trim().toLowerCase();
    const rows = !q ? activeRows : activeRows.filter(function (r) {
      return (r.registrationNo + ' ' + r.ownerName + ' ' + r.slotNumber).toLowerCase().indexOf(q) >= 0;
    });
    activeTable.setRows(rows);
    activeCount.textContent = activeRows.length + ' parked';
  }

  async function loadActive() {
    try { activeRows = await Api.get('/api/parking/active'); renderActive(); }
    catch (e) { UI.toast(e.message, 'error'); }
  }

  // ----------------------------------------------------------------- waiting list
  const waitingTable = UI.dataTable({
    container: document.getElementById('waiting-table'),
    emptyTitle: 'Nobody is waiting',
    emptyText: 'Vehicles are added here when no suitable slot is free.',
    columns: [
      { label: '#', render: function (r) { return r.position; } },
      { label: 'Vehicle', render: function (r) { return '<strong class="mono">' + UI.esc(r.registrationNo) + '</strong>'; } },
      { label: 'Owner', render: function (r) { return UI.esc(r.ownerName || '\u2014'); } },
      { label: 'Category', render: function (r) { return UI.esc(r.vehicleTypeLabel || '\u2014'); } }
    ]
  });
  async function loadWaiting() {
    try { waitingTable.setRows(await Api.get('/api/parking/waiting')); }
    catch (e) { UI.toast(e.message, 'error'); }
  }

  async function loadVehicleList() {
    try {
      const vehicles = await Api.get('/api/vehicles');
      document.getElementById('vehicle-list').innerHTML = vehicles.map(function (v) {
        return '<option value="' + UI.esc(v.registrationNo) + '">' + UI.esc(v.ownerName + (v.parked ? ' (parked)' : '')) + '</option>';
      }).join('');
    } catch (e) { /* the datalist is only a convenience */ }
  }

  function refreshAll() { return Promise.all([loadActive(), loadWaiting(), loadVehicleList()]); }

  // --------------------------------------------------------------------- actions
  allocateForm.addEventListener('submit', async function (e) {
    e.preventDefault();
    if (!validate(allocateForm, allocateInput)) { return; }
    const reg = allocateInput.value.trim().toUpperCase();
    try {
      const r = await UI.busy(allocateBtn, function () { return Api.post('/api/parking/allocate', { registrationNo: reg }); });
      allocateResult.innerHTML = card('ok', '<strong>' + UI.esc(r.message) + '</strong>' + kv([['Vehicle', UI.esc(r.registrationNo)], ['Slot', UI.esc(r.slotNumber)]]));
      UI.toast('Allocated slot ' + r.slotNumber + ' to ' + r.registrationNo, 'success');
      allocateInput.value = '';
    } catch (err) {
      const waiting = err.data && err.data.waitingListed;
      allocateResult.innerHTML = card('bad', '<strong>' + UI.esc(waiting ? 'Added to the waiting list' : 'Could not allocate') + '</strong><div>' + UI.esc(err.message) + '</div>');
      if (waiting) { UI.toast(reg + ' is on the waiting list', 'warn'); }
    }
    refreshAll();
  });

  async function release(reg, btn) {
    const ok = await UI.confirm({ title: 'Release vehicle?', message: reg + ' is leaving and its slot will be freed.', confirmText: 'Release', danger: true });
    if (!ok) { return; }
    try {
      const r = await UI.busy(btn, function () { return Api.post('/api/parking/release', { registrationNo: reg }); });
      UI.toast(r.message, 'success');
    } catch (err) { UI.toast(err.message, 'error'); }
    refreshAll();
  }

  statusForm.addEventListener('submit', async function (e) {
    e.preventDefault();
    if (!validate(statusForm, statusInput)) { return; }
    const reg = statusInput.value.trim().toUpperCase();
    try {
      const s = await UI.busy(statusBtn, function () { return Api.get('/api/parking/status/' + encodeURIComponent(reg)); });
      const rec = s.currentParking || s.lastParking;
      const pairs = [['Owner', UI.esc(s.ownerName) + ' ' + UI.ownerBadge(s.ownerType)], ['Category', UI.typeBadge(s.vehicleType, s.vehicleTypeLabel)]];
      if (s.parked) {
        pairs.push(['Status', UI.badge('Parked', 'green')], ['Slot', UI.esc(rec.slotNumber)], ['Entered', UI.esc(UI.fmtDateTime(rec.entryTime))], ['Parked for', UI.esc(UI.fmtDuration(rec.durationMinutes))]);
      } else if (s.waiting) {
        pairs.push(['Status', UI.badge('On waiting list', 'amber')]);
      } else {
        pairs.push(['Status', UI.badge('Not parked', 'slate')]);
        if (rec) { pairs.push(['Last visit', UI.esc(UI.fmtDateTime(rec.entryTime)) + ' \u2192 ' + UI.esc(UI.fmtDateTime(rec.exitTime)) + ' (slot ' + UI.esc(rec.slotNumber) + ')']); }
      }
      statusResult.innerHTML = card('', '<strong class="mono">' + UI.esc(s.registrationNo) + '</strong>' + kv(pairs));
    } catch (err) {
      statusResult.innerHTML = card('bad', UI.esc(err.message));
    }
  });

  processBtn.addEventListener('click', async function () {
    try {
      const r = await UI.busy(processBtn, function () { return Api.post('/api/parking/waiting/process'); });
      UI.toast(r.message, r.processed ? 'success' : 'info');
    } catch (err) { UI.toast(err.message, 'warn'); }
    refreshAll();
  });

  activeSearch.addEventListener('input', UI.debounce(renderActive, 150));
  Layout.ready.then(function () { refreshAll(); setInterval(loadActive, 30000); });
})();
