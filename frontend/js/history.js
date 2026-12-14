(function () {
  'use strict';

  const search = document.getElementById('search');
  const statusFilter = document.getElementById('filter-status');
  const typeFilter = document.getElementById('filter-type');
  const fromInput = document.getElementById('filter-from');
  const toInput = document.getElementById('filter-to');
  const count = document.getElementById('count');

  const table = UI.dataTable({
    container: document.getElementById('table'),
    emptyTitle: 'No parking records',
    emptyText: 'Nothing matches these filters yet.',
    columns: [
      { label: 'Vehicle', sort: function (r) { return r.registrationNo; }, render: function (r) { return '<strong class="mono">' + UI.esc(r.registrationNo) + '</strong><div class="muted" style="font-size:12px">' + UI.esc(r.vehicleTypeLabel) + '</div>'; } },
      { label: 'Owner', sort: function (r) { return (r.ownerName || '').toLowerCase(); }, render: function (r) { return UI.esc(r.ownerName) + ' ' + UI.ownerBadge(r.ownerType); } },
      { label: 'Slot', sort: function (r) { return r.slotNumber; }, render: function (r) { return '<span class="badge badge-blue plain">' + UI.esc(r.slotNumber) + '</span>'; } },
      { label: 'Entry', sort: function (r) { return r.entryTime; }, className: 'nowrap', render: function (r) { return UI.esc(UI.fmtDateTime(r.entryTime)); } },
      { label: 'Exit', sort: function (r) { return r.exitTime || '9999'; }, className: 'nowrap', render: function (r) { return r.exitTime ? UI.esc(UI.fmtDateTime(r.exitTime)) : '<span class="muted">\u2014</span>'; } },
      { label: 'Duration', sort: function (r) { return r.durationMinutes; }, className: 'nowrap', render: function (r) { return UI.esc(UI.fmtDuration(r.durationMinutes)); } },
      { label: 'Status', sort: function (r) { return r.status; }, render: function (r) { return r.status === 'ACTIVE' ? UI.badge('Parked now', 'green') : UI.badge('Completed', 'slate'); } }
    ]
  });

  async function load() {
    table.loading();
    try {
      const rows = await Api.get('/api/history', {
        q: search.value, status: statusFilter.value, vehicleType: typeFilter.value,
        from: fromInput.value, to: toInput.value
      });
      table.setRows(rows);
      count.textContent = rows.length + (rows.length === 1 ? ' record' : ' records');
    } catch (e) {
      table.setRows([]);
      UI.toast(e.message, 'error');
    }
  }

  document.getElementById('export-btn').addEventListener('click', function () {
    const rows = table.getRows();
    if (!rows.length) { UI.toast('There is nothing to export.', 'warn'); return; }
    UI.downloadCsv('parking-history.csv',
      ['Vehicle', 'Owner', 'Owner type', 'Category', 'Slot', 'Entry', 'Exit', 'Duration (minutes)', 'Status'],
      rows.map(function (r) { return [r.registrationNo, r.ownerName, r.ownerType, r.vehicleTypeLabel, r.slotNumber, r.entryTime, r.exitTime, r.durationMinutes, r.status]; }));
  });
  document.getElementById('clear-btn').addEventListener('click', function () {
    search.value = ''; statusFilter.value = ''; typeFilter.value = ''; fromInput.value = ''; toInput.value = '';
    load();
  });
  search.addEventListener('input', UI.debounce(load, 250));
  [statusFilter, typeFilter, fromInput, toInput].forEach(function (el) { el.addEventListener('change', load); });

  Layout.ready.then(load);
})();
