(function () {
  'use strict';
  const form = document.getElementById('login-form');
  const button = document.getElementById('login-btn');

  // Already signed in? Go straight to the dashboard.
  Api.get('/api/session').then(function (s) { if (s.authenticated) { location.href = 'dashboard.html'; } }).catch(function () {});

  form.addEventListener('submit', async function (e) {
    e.preventDefault();
    UI.formError(form, '');
    if (!UI.validateForm(form)) { return; }
    try {
      await UI.busy(button, function () {
        return Api.post('/api/login', { username: form.elements.namedItem('username').value.trim(), password: form.elements.namedItem('password').value });
      });
      location.href = 'dashboard.html';
    } catch (err) {
      UI.formError(form, err.message);
      form.elements.namedItem('password').value = '';
      form.elements.namedItem('password').focus();
    }
  });
})();
