(function () {
  'use strict';

  const dialog = document.getElementById('form-dialog');
  const form = document.getElementById('form');
  const title = document.getElementById('dialog-title');
  const saveBtn = document.getElementById('save-btn');
  const search = document.getElementById('search');
  const filterType = document.getElementById('filter-type');
  const filterOwner = document.getElementById('filter-owner');
  const count = document.getElementById('count');
  const ownerSelect = document.getElementById('f-owner');
  const ownerHint = document.getElementById('owner-hint');
  const ownerCache = {};
  let editing = null;   // registration number being edited, or null when adding

  const table = UI.dataTable({
    container: document.getElementById('table'),
    emptyTitle: 'No vehicles found',
    emptyText: 'Register a vehicle to see it here, or adjust the filters.',
    columns: [
      { label: 'Vehicle', sort: function (r) { return r.registrationNo; }, render: function (r) { return '<strong class="mono">' + UI.esc(r.registrationNo) + '</strong>'; } },
      { label: 'Category', sort: function (r) { return r.vehicleTypeLabel; }, render: function (r) { return UI.typeBadge(r.vehicleType, r.vehicleTypeLabel); } },
      { label: 'Owner', sort: function (r) { return (r.ownerName || '').toLowerCase(); }, render: function (r) { return UI.esc(r.ownerName); } },
      { label: 'Owner type', sort: function (r) { return r.ownerType; }, render: function (r) { return UI.ownerBadge(r.ownerType) + ' <span class="muted">#' + r.ownerId + '</span>'; } },
      { label: 'Status', sort: function (r) { return r.parked ? 1 : 0; }, render: function (r) { return r.parked ? UI.badge('Parked', 'green') : UI.badge('Not parked', 'slate'); } },
      { label: 'Actions', className: 'actions', render: function (r) {
          const why = r.parked ? ' disabled title="Release the vehicle first"' : '';
          return '<button type="button" class="btn btn-ghost btn-sm" data-action="edit"' + why + '>Edit</button>' +
            '<button type="button" class="btn btn-ghost btn-sm" data-action="delete"' + why + '>Delete</button>';
        } }
    ],
    onAction: function (action, row) {
      if (action === 'edit') { openForm(row); }
      if (action === 'delete') { remove(row); }
    }
  });

  async function load() {
    table.loading();
    try {
      const rows = await Api.get('/api/vehicles', { q: search.value, vehicleType: filterType.value, ownerType: filterOwner.value });
      table.setRows(rows);
      count.textContent = rows.length + (rows.length === 1 ? ' vehicle' : ' vehicles');
    } catch (e) {
      table.setRows([]);
      UI.toast(e.message, 'error');
    }
  }

  let ownerTicket = 0;
  async function loadOwners(ownerType, selectedId) {
    const ticket = ++ownerTicket;   // ignore answers that arrive after a newer request
    const path = ownerType === 'STAFF' ? '/api/staff' : '/api/students';
    ownerSelect.innerHTML = '<option value="">Loading\u2026</option>';
    try {
      const owners = await Api.get(path);
      if (ticket !== ownerTicket) { return; }
      ownerCache[ownerType] = owners;
      const codeKey = ownerType === 'STAFF' ? 'employeeId' : 'enrollmentNo';
      if (!owners.length) {
        ownerSelect.innerHTML = '<option value="">No ' + (ownerType === 'STAFF' ? 'staff' : 'students') + ' yet</option>';
        ownerHint.innerHTML = 'Add one on the <a href="' + (ownerType === 'STAFF' ? 'staff' : 'students') + '.html">' + (ownerType === 'STAFF' ? 'Staff' : 'Students') + '</a> page first.';
        return;
      }
      ownerHint.textContent = '';
      ownerSelect.innerHTML = '<option value="">Select an owner\u2026</option>' + owners.map(function (o) {
        return '<option value="' + o.id + '">' + UI.esc(o.name) + ' (' + UI.esc(o[codeKey]) + ')</option>';
      }).join('');
      if (selectedId) { ownerSelect.value = String(selectedId); }
    } catch (e) {
      if (ticket !== ownerTicket) { return; }
      ownerSelect.innerHTML = '<option value="">Could not load owners</option>';
      UI.toast(e.message, 'error');
    }
  }

  async function openForm(row) {
    UI.clearForm(form);
    editing = row ? row.registrationNo : null;
    title.textContent = row ? 'Edit vehicle' : 'Register vehicle';
    form.elements.namedItem('registrationNo').readOnly = !!row;
    document.getElementById('reg-hint').classList.toggle('hidden', !row);
    if (row) {
      form.elements.namedItem('registrationNo').value = row.registrationNo;
      form.elements.namedItem('ownerType').value = row.ownerType;
      form.elements.namedItem('vehicleType').value = row.vehicleType;
      form.elements.namedItem('ownerName').value = row.ownerName || '';
    }
    UI.openDialog(dialog);
    await loadOwners(form.elements.namedItem('ownerType').value, row ? row.ownerId : null);
    (row ? form.elements.namedItem('vehicleType') : form.elements.namedItem('registrationNo')).focus();
  }

  async function remove(row) {
    const ok = await UI.confirm({
      title: 'Delete vehicle?',
      message: row.registrationNo + ' will be removed. Vehicles that already have parking history cannot be deleted.',
      confirmText: 'Delete', danger: true
    });
    if (!ok) { return; }
    try {
      await Api.del('/api/vehicles/' + encodeURIComponent(row.registrationNo));
      UI.toast('Deleted ' + row.registrationNo, 'success');
      load();
    } catch (e) { UI.toast(e.message, 'error'); }
  }

  form.elements.namedItem('ownerType').addEventListener('change', function () { loadOwners(form.elements.namedItem('ownerType').value, null); });

  form.addEventListener('submit', async function (e) {
    e.preventDefault();
    UI.formError(form, '');
    if (!UI.validateForm(form)) { return; }
    const body = {
      ownerType: form.elements.namedItem('ownerType').value,
      ownerId: Number(form.elements.namedItem('ownerId').value),
      vehicleType: form.elements.namedItem('vehicleType').value,
      ownerName: form.elements.namedItem('ownerName').value.trim()
    };
    try {
      await UI.busy(saveBtn, function () {
        if (editing === null) {
          body.registrationNo = form.elements.namedItem('registrationNo').value.trim().toUpperCase();
          return Api.post('/api/vehicles', body);
        }
        return Api.put('/api/vehicles/' + encodeURIComponent(editing), body);
      });
      UI.closeDialog(dialog);
      UI.toast(editing === null ? 'Vehicle registered' : 'Vehicle updated', 'success');
      load();
    } catch (err) { UI.formError(form, err.message); }
  });

  document.getElementById('add-btn').addEventListener('click', function () { openForm(null); });
  search.addEventListener('input', UI.debounce(load, 250));
  filterType.addEventListener('change', load);
  filterOwner.addEventListener('change', load);

  Layout.ready.then(load);
})();
