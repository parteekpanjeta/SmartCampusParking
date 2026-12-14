(function () {
  'use strict';

  const CARDS = [
    ['totalSlots', 'Total parking slots', 'slots', 'blue'],
    ['availableSlots', 'Available slots', 'parking', 'green'],
    ['occupiedSlots', 'Occupied slots', 'vehicles', 'amber'],
    ['totalStudents', 'Registered students', 'students', 'violet'],
    ['totalStaff', 'Registered staff', 'staff', 'slate'],
    ['totalVehicles', 'Registered vehicles', 'vehicles', 'blue'],
    ['todayEntries', "Today's entries", 'parking', 'green'],
    ['todayExits', "Today's exits", 'logout', 'red']
  ];
  const statsEl = document.getElementById('stats');
  const errorEl = document.getElementById('load-error');

  function renderStats(stats) {
    statsEl.innerHTML = CARDS.map(function (c) {
      return '<div class="stat-card"><div class="stat-icon tone-' + c[3] + '">' + Layout.icon(c[2]) + '</div>' +
        '<div><div class="stat-label">' + c[1] + '</div><div class="stat-value">' + UI.esc(stats[c[0]]) + '</div></div></div>';
    }).join('');
  }

  function renderActivity(rows) {
    const el = document.getElementById('activity');
    if (!rows.length) { el.innerHTML = '<div class="empty"><strong>No activity yet</strong>Entries and exits will appear here.</div>'; return; }
    el.innerHTML = '<ul class="activity">' + rows.map(function (r) {
      const entry = r.event === 'ENTRY';
      return '<li><div class="dot ' + (entry ? 'tone-green' : 'tone-red') + '">' + (entry ? 'IN' : 'OUT') + '</div>' +
        '<div class="meta"><div><strong>' + UI.esc(r.registrationNo) + '</strong></div>' +
        '<div class="sub">' + (entry ? 'Entered' : 'Left') + ' slot ' + UI.esc(r.slotNumber) + '</div></div>' +
        '<time datetime="' + UI.esc(r.time) + '">' + UI.esc(UI.fmtTime(r.time)) + '</time></li>';
    }).join('') + '</ul>';
  }

  async function load() {
    try {
      const data = await Api.get('/api/dashboard');
      errorEl.classList.add('hidden');
      renderStats(data.stats);

      Charts.donut(document.getElementById('occupancy-chart'), [
        { label: 'Available', value: data.stats.availableSlots, color: '#10b981' },
        { label: 'Occupied', value: data.stats.occupiedSlots, color: '#2563eb' }
      ], { centerValue: data.stats.totalSlots ? Math.round(data.stats.occupiedSlots * 100 / data.stats.totalSlots) + '%' : '0%', centerLabel: 'occupied', title: 'Parking occupancy', emptyText: 'No parking slots defined yet.' });

      Charts.donut(document.getElementById('category-chart'),
        data.vehicleCategories.map(function (c, i) { return { label: c.label, value: c.count, color: Charts.PALETTE[i] }; }),
        { centerLabel: 'vehicles', title: 'Vehicle categories', emptyText: 'No vehicles registered yet.' });

      Charts.meters(document.getElementById('availability'),
        data.slotGroups.map(function (g) {
          return { label: (g.ownerType === 'STAFF' ? 'Staff' : 'Student') + ' \u00B7 ' + g.vehicleTypeLabel, used: g.occupied, total: g.total };
        }), {
          rightText: function (r, pct) { return (r.total - r.used) + ' free of ' + r.total + ' (' + pct + '% full)'; },
          emptyText: 'No parking slots defined yet.'
        });

      renderActivity(data.recentActivity);
      document.getElementById('waiting').textContent = data.waitingCount ? data.waitingCount + ' vehicle(s) waiting' : '';
      document.getElementById('updated').textContent = 'Updated ' + new Date().toLocaleTimeString();
    } catch (e) {
      errorEl.textContent = e.message;
      errorEl.classList.remove('hidden');
    }
  }

  Layout.ready.then(function () {
    renderStats({});
    load();
    setInterval(load, 15000);
  });
})();
