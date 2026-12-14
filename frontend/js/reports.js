(function () {
  'use strict';

  const errorEl = document.getElementById('load-error');
  const topTable = UI.dataTable({
    container: document.getElementById('top-table'),
    pageSize: 10,
    emptyTitle: 'No parking records yet',
    emptyText: 'Statistics appear once vehicles have parked.',
    columns: [
      { label: '#', render: function (r) { return r._rank; } },
      { label: 'Vehicle', render: function (r) { return '<strong class="mono">' + UI.esc(r.registrationNo) + '</strong>'; } },
      { label: 'Owner', render: function (r) { return UI.esc(r.ownerName); } },
      { label: 'Visits', render: function (r) { return UI.badge(r.visits, 'blue', true); } },
      { label: 'Total time parked', render: function (r) { return UI.esc(UI.fmtDuration(r.totalMinutes)); } }
    ]
  });

  function card(label, value, tone, icon) {
    return '<div class="stat-card"><div class="stat-icon tone-' + tone + '">' + Layout.icon(icon) + '</div>' +
      '<div><div class="stat-label">' + label + '</div><div class="stat-value">' + UI.esc(value) + '</div></div></div>';
  }

  async function load() {
    try {
      const d = await Api.get('/api/reports');
      errorEl.classList.add('hidden');
      const s = d.summary;
      document.getElementById('summary').innerHTML =
        card('Total parking records', s.totalRecords, 'blue', 'history') +
        card('Completed visits', s.completed, 'green', 'parking') +
        card('Parked right now', s.active, 'amber', 'vehicles') +
        card('Average stay', UI.fmtDuration(s.averageMinutes), 'violet', 'history') +
        card('Longest stay', UI.fmtDuration(s.longestMinutes), 'slate', 'history');

      Charts.bars(document.getElementById('daily-chart'),
        d.dailyTraffic.map(function (x) { return new Date(x.date + 'T00:00:00').toLocaleDateString(undefined, { weekday: 'short', day: 'numeric' }); }),
        [{ name: 'Entries', values: d.dailyTraffic.map(function (x) { return x.entries; }), color: '#2563eb' },
         { name: 'Exits', values: d.dailyTraffic.map(function (x) { return x.exits; }), color: '#f59e0b' }],
        { title: 'Entries and exits per day', emptyText: 'No traffic in the last 7 days.' });

      Charts.bars(document.getElementById('hour-chart'),
        d.entriesByHour.map(function (_, h) { return String(h); }),
        [{ name: 'Entries', values: d.entriesByHour, color: '#10b981' }],
        { title: 'Entries by hour', emptyText: 'No entries recorded yet.' });

      Charts.donut(document.getElementById('category-chart'),
        d.vehicleCategories.map(function (c, i) { return { label: c.label, value: c.count, color: Charts.PALETTE[i] }; }),
        { centerLabel: 'vehicles', title: 'Vehicle categories', emptyText: 'No vehicles registered yet.' });

      Charts.meters(document.getElementById('utilisation'),
        d.slotGroups.map(function (g) {
          return { label: (g.ownerType === 'STAFF' ? 'Staff' : 'Student') + ' \u00B7 ' + g.vehicleTypeLabel, used: g.occupied, total: g.total };
        }), { rightText: function (r, pct) { return r.used + ' of ' + r.total + ' (' + pct + '%)'; }, emptyText: 'No parking slots defined yet.' });

      topTable.setRows(d.topVehicles.map(function (v, i) { v._rank = i + 1; return v; }));
    } catch (e) {
      errorEl.textContent = e.message;
      errorEl.classList.remove('hidden');
    }
  }

  document.getElementById('refresh-btn').addEventListener('click', load);
  Layout.ready.then(load);
})();
