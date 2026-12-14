/* Shared logic for the Student and Staff pages. */
(function () {
  'use strict';

  window.PeoplePage = {
    init: function (cfg) {
      const dialog = document.getElementById('form-dialog');
      const form = document.getElementById('form');
      const title = document.getElementById('dialog-title');
      const saveBtn = document.getElementById('save-btn');
      const search = document.getElementById('search');
      const count = document.getElementById('count');
      const vehicleSection = cfg.vehicleFields ? document.getElementById('vehicle-fields') : null;
      const vehicleInputs = vehicleSection ? vehicleSection.querySelectorAll('input, select') : [];
      let editingId = null;

      const table = UI.dataTable({
        container: document.getElementById('table'),
        emptyTitle: 'No ' + cfg.plural + ' found',
        emptyText: 'Use the Add button to create the first one.',
        columns: [
          { label: 'ID', sort: function (r) { return r.id; }, render: function (r) { return '<span class="muted">#' + r.id + '</span>'; } },
          { label: 'Name', sort: function (r) { return r.name.toLowerCase(); }, render: function (r) { return '<strong>' + UI.esc(r.name) + '</strong>'; } },
          { label: cfg.codeLabel, sort: function (r) { return r[cfg.codeKey].toLowerCase(); }, render: function (r) { return '<span class="mono">' + UI.esc(r[cfg.codeKey]) + '</span>'; } },
          { label: 'Department', sort: function (r) { return r.department.toLowerCase(); }, render: function (r) { return UI.esc(r.department); } },
          { label: 'Vehicles', sort: function (r) { return r.vehicleCount; }, render: function (r) { return UI.badge(r.vehicleCount, r.vehicleCount ? 'blue' : 'slate', true); } },
          { label: 'Actions', className: 'actions', render: function (r) {
              return '<button type="button" class="btn btn-ghost btn-sm" data-action="edit">Edit</button>' +
                '<button type="button" class="btn btn-ghost btn-sm" data-action="delete"' +
                (r.vehicleCount ? ' disabled title="Delete this ' + UI.esc(cfg.singular) + '\u2019s vehicles first"' : '') + '>Delete</button>';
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
          const rows = await Api.get(cfg.path, { q: search.value });
          table.setRows(rows);
          count.textContent = rows.length + ' ' + (rows.length === 1 ? cfg.singular : cfg.plural);
        } catch (e) {
          table.setRows([]);
          UI.toast(e.message, 'error');
        }
      }

      function openForm(row) {
        UI.clearForm(form);
        editingId = row ? row.id : null;
        title.textContent = (row ? 'Edit ' : 'Add ') + cfg.singular;
        if (vehicleSection) {
          vehicleSection.classList.toggle('hidden', !!row);
          vehicleInputs.forEach(function (input) { input.disabled = !!row; });
        }
        if (row) {
          form.elements.namedItem('name').value = row.name;
          form.elements.namedItem('code').value = row[cfg.codeKey];
          form.elements.namedItem('department').value = row.department;
        }
        UI.openDialog(dialog);
        form.elements.namedItem('name').focus();
      }

      async function remove(row) {
        const ok = await UI.confirm({
          title: 'Delete ' + cfg.singular + '?',
          message: row.name + ' (' + row[cfg.codeKey] + ') will be permanently removed.',
          confirmText: 'Delete', danger: true
        });
        if (!ok) { return; }
        try {
          await Api.del(cfg.path + '/' + row.id);
          UI.toast('Deleted ' + row.name, 'success');
          load();
        } catch (e) { UI.toast(e.message, 'error'); }
      }

      form.addEventListener('submit', async function (e) {
        e.preventDefault();
        UI.formError(form, '');
        if (!UI.validateForm(form)) { return; }
        const body = { name: form.elements.namedItem('name').value.trim(), department: form.elements.namedItem('department').value.trim() };
        body[cfg.codeKey] = form.elements.namedItem('code').value.trim();
        if (vehicleSection && editingId === null) {
          body.registrationNo = form.elements.namedItem('registrationNo').value.trim().toUpperCase();
          body.vehicleType = form.elements.namedItem('vehicleType').value;
        }
        try {
          await UI.busy(saveBtn, function () {
            return editingId === null ? Api.post(cfg.path, body) : Api.put(cfg.path + '/' + editingId, body);
          });
          UI.closeDialog(dialog);
          if (editingId === null && vehicleSection) {
            UI.toast('Registered ' + body.name + ' and vehicle ' + body.registrationNo, 'success');
          } else {
            UI.toast(editingId === null ? 'Added ' + body.name : 'Saved changes to ' + body.name, 'success');
          }
          load();
        } catch (err) { UI.formError(form, err.message); }
      });

      document.getElementById('add-btn').addEventListener('click', function () { openForm(null); });
      search.addEventListener('input', UI.debounce(load, 250));

      Layout.ready.then(load);
    }
  };
})();
