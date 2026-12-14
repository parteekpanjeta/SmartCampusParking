/* Shared UI helpers: escaping, toasts, dialogs, validation and data tables. */
(function () {
  'use strict';

  const ESCAPES = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
  function esc(value) {
    return String(value === null || value === undefined ? '' : value).replace(/[&<>"']/g, function (c) { return ESCAPES[c]; });
  }

  function debounce(fn, ms) {
    let timer;
    return function () {
      const args = arguments;
      clearTimeout(timer);
      timer = setTimeout(function () { fn.apply(null, args); }, ms);
    };
  }

  // ---------------------------------------------------------------- formatting
  function fmtDateTime(iso) {
    if (!iso) { return '\u2014'; }
    const d = new Date(iso);
    if (isNaN(d)) { return esc(iso); }
    return d.toLocaleString(undefined, { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' });
  }
  function fmtTime(iso) {
    if (!iso) { return ''; }
    const d = new Date(iso);
    const today = new Date();
    const sameDay = d.toDateString() === today.toDateString();
    return sameDay
      ? d.toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit' })
      : d.toLocaleDateString(undefined, { day: '2-digit', month: 'short' }) + ', ' + d.toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit' });
  }
  function fmtDuration(minutes) {
    const m = Math.max(0, Math.round(Number(minutes) || 0));
    if (m < 1) { return '< 1 min'; }
    const h = Math.floor(m / 60);
    const rest = m % 60;
    return h ? h + 'h ' + String(rest).padStart(2, '0') + 'm' : rest + ' min';
  }
  function badge(text, tone, plain) {
    return '<span class="badge badge-' + (tone || 'slate') + (plain ? ' plain' : '') + '">' + esc(text) + '</span>';
  }
  const TYPE_TONES = { CAR: 'blue', BIKE: 'amber', ELECTRIC_CAR: 'green' };
  function typeBadge(type, label) { return badge(label || type, TYPE_TONES[type] || 'slate', true); }
  function ownerBadge(ownerType) { return badge(ownerType === 'STAFF' ? 'Staff' : 'Student', ownerType === 'STAFF' ? 'violet' : 'blue', true); }

  // -------------------------------------------------------------------- toasts
  function toast(message, type, ms) {
    let stack = document.querySelector('.toast-stack');
    if (!stack) {
      stack = document.createElement('div');
      stack.className = 'toast-stack';
      stack.setAttribute('role', 'status');
      stack.setAttribute('aria-live', 'polite');
      document.body.appendChild(stack);
    }
    const el = document.createElement('div');
    el.className = 'toast ' + (type || 'info');
    el.textContent = message;
    stack.appendChild(el);
    setTimeout(function () {
      el.style.opacity = '0';
      el.style.transition = 'opacity .25s';
      setTimeout(function () { el.remove(); }, 260);
    }, ms || 4200);
  }

  // ------------------------------------------------------------------- dialogs
  function openDialog(dialog) {
    if (typeof dialog.showModal === 'function') { dialog.showModal(); } else { dialog.setAttribute('open', ''); }
  }
  function closeDialog(dialog) {
    if (typeof dialog.close === 'function') { dialog.close(); } else { dialog.removeAttribute('open'); }
  }
  function wireDialog(dialog) {
    dialog.querySelectorAll('[data-close]').forEach(function (btn) {
      btn.addEventListener('click', function () { closeDialog(dialog); });
    });
    dialog.addEventListener('click', function (e) { if (e.target === dialog) { closeDialog(dialog); } });
  }

  function confirmDialog(options) {
    return new Promise(function (resolve) {
      const dialog = document.createElement('dialog');
      dialog.className = 'modal';
      dialog.innerHTML =
        '<div class="modal-head"><h3></h3></div>' +
        '<div class="modal-body"><p style="margin:0 0 14px"></p></div>' +
        '<div class="modal-foot"><button type="button" class="btn btn-ghost" data-no>Cancel</button>' +
        '<button type="button" class="btn" data-yes></button></div>';
      dialog.querySelector('h3').textContent = options.title || 'Are you sure?';
      dialog.querySelector('p').textContent = options.message || '';
      const yes = dialog.querySelector('[data-yes]');
      yes.textContent = options.confirmText || 'Confirm';
      yes.classList.add(options.danger ? 'btn-danger' : 'btn-primary');
      function finish(result) { closeDialog(dialog); dialog.remove(); resolve(result); }
      yes.addEventListener('click', function () { finish(true); });
      dialog.querySelector('[data-no]').addEventListener('click', function () { finish(false); });
      dialog.addEventListener('cancel', function (e) { e.preventDefault(); finish(false); });
      document.body.appendChild(dialog);
      openDialog(dialog);
    });
  }

  // ---------------------------------------------------------- form validation
  /** Validates with the browser's rules (required, pattern, maxlength...) and shows messages inline. */
  function validateForm(form) {
    let valid = true;
    let firstBad = null;
    form.querySelectorAll('.field').forEach(function (field) {
      const input = field.querySelector('input, select');
      if (!input) { return; }
      const error = field.querySelector('.field-error');
      let message = '';
      if (!input.disabled && !input.readOnly && !input.checkValidity()) {
        message = input.dataset.message || input.validationMessage || 'Please check this field.';
        if (input.validity.valueMissing) { message = 'This field is required.'; }
      }
      field.classList.toggle('invalid', !!message);
      if (error) { error.textContent = message; }
      if (message) { valid = false; firstBad = firstBad || input; }
    });
    if (firstBad) { firstBad.focus(); }
    return valid;
  }
  function clearForm(form) {
    form.reset();
    form.querySelectorAll('.field').forEach(function (f) { f.classList.remove('invalid'); });
    form.querySelectorAll('.field-error').forEach(function (e) { e.textContent = ''; });
    const err = form.querySelector('.form-error');
    if (err) { err.classList.add('hidden'); err.textContent = ''; }
  }
  function formError(form, message) {
    const err = form.querySelector('.form-error');
    if (!err) { toast(message, 'error'); return; }
    err.textContent = message;
    err.classList.toggle('hidden', !message);
  }

  /** Disables a button and shows a spinner while an async action runs. */
  async function busy(button, work) {
    const original = button.innerHTML;
    button.disabled = true;
    button.innerHTML = '<span class="spin"></span>';
    try { return await work(); }
    finally { button.disabled = false; button.innerHTML = original; }
  }

  // --------------------------------------------------------------- data tables
  /**
   * options: { container, columns:[{label, render(row)->html, sort(row)->value, className}],
   *            pageSize, emptyTitle, emptyText, onAction(name,row) }
   */
  function dataTable(options) {
    const state = { rows: [], page: 1, pageSize: options.pageSize || 10, sortIndex: -1, sortDir: 1 };
    const root = options.container;
    root.innerHTML = '';

    const wrap = document.createElement('div');
    wrap.className = 'table-wrap';
    const table = document.createElement('table');
    table.className = 'data';
    const head = document.createElement('thead');
    const body = document.createElement('tbody');
    table.appendChild(head);
    table.appendChild(body);
    wrap.appendChild(table);
    const foot = document.createElement('div');
    foot.className = 'table-foot';
    root.appendChild(wrap);
    root.appendChild(foot);

    function renderHead() {
      const tr = document.createElement('tr');
      options.columns.forEach(function (col, index) {
        const th = document.createElement('th');
        th.textContent = col.label;
        if (col.sort) {
          th.className = 'sortable';
          th.setAttribute('aria-sort', state.sortIndex === index ? (state.sortDir === 1 ? 'ascending' : 'descending') : 'none');
          if (state.sortIndex === index) {
            const arrow = document.createElement('span');
            arrow.className = 'arrow';
            arrow.textContent = state.sortDir === 1 ? '\u25B2' : '\u25BC';
            th.appendChild(arrow);
          }
          th.addEventListener('click', function () {
            if (state.sortIndex === index) { state.sortDir = -state.sortDir; } else { state.sortIndex = index; state.sortDir = 1; }
            state.page = 1;
            render();
          });
        }
        tr.appendChild(th);
      });
      head.innerHTML = '';
      head.appendChild(tr);
    }

    function sorted() {
      const rows = state.rows.slice();
      if (state.sortIndex >= 0) {
        const get = options.columns[state.sortIndex].sort;
        rows.sort(function (a, b) {
          const x = get(a), y = get(b);
          if (x === y) { return 0; }
          return (x > y ? 1 : -1) * state.sortDir;
        });
      }
      return rows;
    }

    function render() {
      renderHead();
      const rows = sorted();
      const pages = Math.max(1, Math.ceil(rows.length / state.pageSize));
      if (state.page > pages) { state.page = pages; }
      const start = (state.page - 1) * state.pageSize;
      const slice = rows.slice(start, start + state.pageSize);

      body.innerHTML = '';
      if (!rows.length) {
        const tr = document.createElement('tr');
        const td = document.createElement('td');
        td.colSpan = options.columns.length;
        td.innerHTML = '<div class="empty"><strong>' + esc(options.emptyTitle || 'Nothing to show') + '</strong>' + esc(options.emptyText || '') + '</div>';
        tr.appendChild(td);
        body.appendChild(tr);
      }
      slice.forEach(function (row) {
        const tr = document.createElement('tr');
        options.columns.forEach(function (col) {
          const td = document.createElement('td');
          if (col.className) { td.className = col.className; }
          td.innerHTML = col.render(row);
          tr.appendChild(td);
        });
        tr.addEventListener('click', function (e) {
          const btn = e.target.closest('[data-action]');
          if (btn && !btn.disabled && options.onAction) { options.onAction(btn.dataset.action, row, btn); }
        });
        body.appendChild(tr);
      });

      const from = rows.length ? start + 1 : 0;
      foot.innerHTML =
        '<span>Showing ' + from + '\u2013' + Math.min(start + state.pageSize, rows.length) + ' of ' + rows.length + '</span>' +
        '<div class="pager"><select class="select" aria-label="Rows per page">' +
        [10, 25, 50].map(function (n) { return '<option value="' + n + '"' + (n === state.pageSize ? ' selected' : '') + '>' + n + ' / page</option>'; }).join('') +
        '</select><button type="button" class="btn btn-ghost btn-sm" data-prev' + (state.page <= 1 ? ' disabled' : '') + '>Prev</button>' +
        '<span>Page ' + state.page + ' of ' + pages + '</span>' +
        '<button type="button" class="btn btn-ghost btn-sm" data-next' + (state.page >= pages ? ' disabled' : '') + '>Next</button></div>';
      foot.querySelector('select').addEventListener('change', function (e) { state.pageSize = Number(e.target.value); state.page = 1; render(); });
      foot.querySelector('[data-prev]').addEventListener('click', function () { state.page--; render(); });
      foot.querySelector('[data-next]').addEventListener('click', function () { state.page++; render(); });
    }

    function showLoading() {
      body.innerHTML = '';
      for (let i = 0; i < 4; i++) {
        const tr = document.createElement('tr');
        const td = document.createElement('td');
        td.colSpan = options.columns.length;
        td.innerHTML = '<div class="skeleton"></div>';
        tr.appendChild(td);
        body.appendChild(tr);
      }
    }

    renderHead();
    return {
      setRows: function (rows) { state.rows = rows || []; render(); },
      getRows: function () { return state.rows; },
      loading: showLoading
    };
  }

  // ----------------------------------------------------------------- CSV export
  function downloadCsv(filename, headers, rows) {
    function cell(v) {
      let s = v === null || v === undefined ? '' : String(v);
      if (/^[=+\-@]/.test(s)) { s = "'" + s; }         // neutralise spreadsheet formulas
      return '"' + s.replace(/"/g, '""') + '"';
    }
    const lines = [headers.map(cell).join(',')].concat(rows.map(function (r) { return r.map(cell).join(','); }));
    const blob = new Blob(['\uFEFF' + lines.join('\r\n')], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(function () { URL.revokeObjectURL(url); }, 1000);
  }

  window.UI = {
    esc: esc, debounce: debounce, toast: toast, confirm: confirmDialog,
    openDialog: openDialog, closeDialog: closeDialog, wireDialog: wireDialog,
    validateForm: validateForm, clearForm: clearForm, formError: formError, busy: busy,
    dataTable: dataTable, downloadCsv: downloadCsv,
    fmtDateTime: fmtDateTime, fmtTime: fmtTime, fmtDuration: fmtDuration,
    badge: badge, typeBadge: typeBadge, ownerBadge: ownerBadge
  };
})();
