(function () {
  'use strict';

  const statusFilter = document.getElementById('filter-status');
  const ownerFilter = document.getElementById('filter-owner');
  const typeFilter = document.getElementById('filter-type');
  const zonesEl = document.getElementById('zones');
  const statsEl = document.getElementById('slot-stats');
  const count = document.getElementById('count');
  const dialog = document.getElementById('form-dialog');
  const form = document.getElementById('form');
  const saveBtn = document.getElementById('save-btn');

  function stat(label, value, tone, icon) {
    return '<div class="stat-card"><div class="stat-icon tone-' + tone + '">' + Layout.icon(icon) + '</div>' +
      '<div><div class="stat-label">' + label + '</div><div class="stat-value">' + value + '</div></div></div>';
  }

  function render(slots) {
    const free = slots.filter(function (s) { return s.status === 'AVAILABLE'; }).length;
    statsEl.innerHTML = stat('Slots shown', slots.length, 'blue', 'slots') +
      stat('Available', free, 'green', 'parking') + stat('Occupied', slots.length - free, 'amber', 'vehicles');
    count.textContent = slots.length + (slots.length === 1 ? ' slot' : ' slots');

    if (!slots.length) {
      zonesEl.innerHTML = '<div class="empty"><strong>No slots match</strong>Change the filters or add a slot.</div>';
      return;
    }
    const zones = {};
    slots.forEach(function (s) {
      const key = s.zone + '|' + s.ownerType + '|' + s.vehicleType;
      (zones[key] = zones[key] || { zone: s.zone, ownerType: s.ownerType, label: s.vehicleTypeLabel, type: s.vehicleType, slots: [] }).slots.push(s);
    });
    zonesEl.innerHTML = Object.keys(zones).sort().map(function (key) {
      const z = zones[key];
      return '<div class="zone"><h4>Zone ' + UI.esc(z.zone) + ' ' + UI.ownerBadge(z.ownerType) + ' ' + UI.typeBadge(z.type, z.label) + '</h4>' +
        '<div class="slot-grid">' + z.slots.map(function (s) {
          const busy = s.status === 'OCCUPIED';
          const tip = busy ? s.slotNumber + ' - occupied by ' + s.occupiedBy : s.slotNumber + ' - available';
          return '<div class="slot ' + (busy ? 'busy' : 'free') + '" title="' + UI.esc(tip) + '">' + UI.esc(s.slotNumber) +
            '<small>' + (busy ? UI.esc(s.occupiedBy) : 'Free') + '</small></div>';
        }).join('') + '</div></div>';
    }).join('');
  }

  async function load() {
    try {
      render(await Api.get('/api/slots', { status: statusFilter.value, ownerType: ownerFilter.value, vehicleType: typeFilter.value }));
    } catch (e) {
      zonesEl.innerHTML = '<div class="empty"><strong>Could not load slots</strong>' + UI.esc(e.message) + '</div>';
    }
  }

  form.addEventListener('submit', async function (e) {
    e.preventDefault();
    UI.formError(form, '');
    if (!UI.validateForm(form)) { return; }
    try {
      await UI.busy(saveBtn, function () {
        return Api.post('/api/slots', {
          slotNumber: form.elements.namedItem('slotNumber').value.trim(), zone: form.elements.namedItem('zone').value.trim(),
          ownerType: form.elements.namedItem('ownerType').value, vehicleType: form.elements.namedItem('vehicleType').value
        });
      });
      UI.closeDialog(dialog);
      UI.toast('Slot added', 'success');
      load();
    } catch (err) { UI.formError(form, err.message); }
  });

  document.getElementById('add-btn').addEventListener('click', function () {
    UI.clearForm(form);
    UI.openDialog(dialog);
    form.elements.namedItem('slotNumber').focus();
  });
  [statusFilter, ownerFilter, typeFilter].forEach(function (el) { el.addEventListener('change', load); });

  Layout.ready.then(function () { load(); setInterval(load, 20000); });
})();
