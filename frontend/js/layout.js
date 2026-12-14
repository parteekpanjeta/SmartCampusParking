/* Page shell: sidebar, top bar, login check. Pages wait on Layout.ready before loading data. */
(function () {
  'use strict';

  const ICONS = {
    dashboard: '<path d="M3 3h7v9H3zM14 3h7v5h-7zM14 12h7v9h-7zM3 16h7v5H3z"/>',
    students: '<path d="m22 9-10-5L2 9l10 5 10-5z"/><path d="M6 11.5V16c0 1.5 2.7 3 6 3s6-1.5 6-3v-4.5"/>',
    staff: '<rect x="3" y="7" width="18" height="13" rx="2"/><path d="M8 7V5a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2M3 13h18"/>',
    vehicles: '<path d="M5 17H3v-5l2-5h14l2 5v5h-2"/><circle cx="7.5" cy="17" r="2"/><circle cx="16.5" cy="17" r="2"/><path d="M3 12h18"/>',
    slots: '<rect x="3" y="3" width="18" height="18" rx="3"/><path d="M9 17V7h4a3 3 0 0 1 0 6H9"/>',
    parking: '<path d="M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4"/><path d="m10 17 5-5-5-5M15 12H3"/>',
    history: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
    reports: '<path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/>',
    logout: '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9"/>',
    menu: '<path d="M3 6h18M3 12h18M3 18h18"/>'
  };
  function icon(name) {
    return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">' + ICONS[name] + '</svg>';
  }

  const NAV = [
    ['Overview', [['dashboard', 'Dashboard', 'dashboard.html']]],
    ['People', [['students', 'Students', 'students.html'], ['staff', 'Staff', 'staff.html'], ['vehicles', 'Vehicles', 'vehicles.html']]],
    ['Parking', [['slots', 'Parking Slots', 'slots.html'], ['parking', 'Allocation', 'parking.html'], ['history', 'History', 'history.html']]],
    ['Insights', [['reports', 'Reports', 'reports.html']]]
  ];

  let resolveReady;
  const ready = new Promise(function (resolve) { resolveReady = resolve; });

  async function init() {
    let session;
    try {
      session = await Api.get('/api/session');
    } catch (e) {
      document.body.innerHTML = '<div class="empty" style="padding:80px"><strong>Server not reachable</strong>' + UI.esc(e.message) + '</div>';
      return;
    }
    if (!session.authenticated) { location.href = 'login.html'; return; }

    const page = document.querySelector('main.page');
    const current = document.body.dataset.page;
    const title = document.body.dataset.title || document.title;

    const shell = document.createElement('div');
    shell.className = 'app-shell';

    const sidebar = document.createElement('aside');
    sidebar.className = 'sidebar';
    sidebar.setAttribute('aria-label', 'Main navigation');
    let nav = '';
    NAV.forEach(function (group) {
      nav += '<div class="nav-label">' + UI.esc(group[0]) + '</div>';
      group[1].forEach(function (item) {
        nav += '<a href="' + item[2] + '"' + (item[0] === current ? ' class="active" aria-current="page"' : '') + '>' + icon(item[0]) + '<span>' + UI.esc(item[1]) + '</span></a>';
      });
    });
    sidebar.innerHTML =
      '<div class="brand"><div class="brand-mark">P</div><div><div class="brand-name">Smart Campus</div><div class="brand-sub">Parking Management</div></div></div>' +
      '<nav class="nav">' + nav + '</nav><div class="sidebar-foot">Signed in as ' + UI.esc(session.username) + '</div>';

    const scrim = document.createElement('div');
    scrim.className = 'scrim';
    function toggle(open) {
      sidebar.classList.toggle('open', open);
      scrim.classList.toggle('show', open);
    }
    scrim.addEventListener('click', function () { toggle(false); });

    const main = document.createElement('div');
    main.className = 'main';
    const top = document.createElement('header');
    top.className = 'topbar';
    top.innerHTML =
      '<button class="menu-btn" type="button" aria-label="Open menu">' + icon('menu') + '</button>' +
      '<h2>' + UI.esc(title) + '</h2>' +
      '<div class="user-chip"><div class="avatar">' + UI.esc(session.username.charAt(0)) + '</div>' +
      '<div class="who-wrap"><div class="who">' + UI.esc(session.username) + '</div><div class="role">Administrator</div></div></div>' +
      '<button class="btn btn-ghost btn-sm" type="button" id="logout-btn">' + icon('logout') + 'Logout</button>';
    top.querySelector('.menu-btn').addEventListener('click', function () { toggle(true); });
    top.querySelector('#logout-btn').addEventListener('click', async function () {
      try { await Api.post('/api/logout'); } catch (e) { /* ignore */ }
      location.href = 'login.html';
    });

    if (session.defaultCredentials) {
      const banner = document.createElement('div');
      banner.className = 'banner';
      banner.textContent = 'This server is using the default admin login. Set the ADMIN_USERNAME and ADMIN_PASSWORD environment variables before real use.';
      page.insertBefore(banner, page.firstChild);
    }

    main.appendChild(top);
    main.appendChild(page);
    shell.appendChild(sidebar);
    shell.appendChild(scrim);
    shell.appendChild(main);
    document.body.insertBefore(shell, document.body.firstChild);

    document.querySelectorAll('dialog.modal').forEach(UI.wireDialog);
    resolveReady(session);
  }

  window.Layout = { ready: ready, icon: icon };
  document.addEventListener('DOMContentLoaded', init);
})();
