/* Tiny SVG charts (no libraries). */
(function () {
  'use strict';

  const NS = 'http://www.w3.org/2000/svg';
  const PALETTE = ['#2563eb', '#10b981', '#f59e0b', '#8b5cf6', '#ef4444', '#06b6d4'];

  function svg(tag, attrs, parent) {
    const el = document.createElementNS(NS, tag);
    Object.keys(attrs || {}).forEach(function (k) { el.setAttribute(k, attrs[k]); });
    if (parent) { parent.appendChild(el); }
    return el;
  }
  function text(parent, attrs, content) {
    const t = svg('text', attrs, parent);
    t.textContent = content;
    return t;
  }
  function emptyState(container, message) {
    container.innerHTML = '';
    const d = document.createElement('div');
    d.className = 'empty';
    d.textContent = message || 'No data yet';
    container.appendChild(d);
  }

  /** items: [{label, value, color?}] */
  function donut(container, items, options) {
    options = options || {};
    container.innerHTML = '';
    const total = items.reduce(function (s, i) { return s + i.value; }, 0);
    if (!items.length || total === 0) { emptyState(container, options.emptyText); return; }

    const box = document.createElement('div');
    box.className = 'chart-box';
    const size = 190, r = 70, c = 2 * Math.PI * r;
    const root = svg('svg', { viewBox: '0 0 ' + size + ' ' + size, width: size, height: size, role: 'img', 'aria-label': options.title || 'Chart' }, box);
    svg('circle', { cx: size / 2, cy: size / 2, r: r, fill: 'none', stroke: '#eef2f7', 'stroke-width': 26 }, root);

    let offset = 0;
    items.forEach(function (item, i) {
      if (item.value <= 0) { return; }
      const len = (item.value / total) * c;
      const seg = svg('circle', {
        cx: size / 2, cy: size / 2, r: r, fill: 'none', stroke: item.color || PALETTE[i % PALETTE.length],
        'stroke-width': 26, 'stroke-dasharray': len + ' ' + (c - len), 'stroke-dashoffset': -offset,
        transform: 'rotate(-90 ' + size / 2 + ' ' + size / 2 + ')'
      }, root);
      const title = svg('title', {}, seg);
      title.textContent = item.label + ': ' + item.value;
      offset += len;
    });
    text(root, { x: size / 2, y: size / 2 + 4, 'text-anchor': 'middle', 'font-size': 26, 'font-weight': 700, fill: '#0f172a' }, options.centerValue !== undefined ? options.centerValue : total);
    text(root, { x: size / 2, y: size / 2 + 24, 'text-anchor': 'middle', 'font-size': 12, fill: '#64748b' }, options.centerLabel || 'Total');

    const legend = document.createElement('div');
    legend.className = 'legend';
    items.forEach(function (item, i) {
      const row = document.createElement('div');
      row.className = 'legend-item';
      const dot = document.createElement('span');
      dot.className = 'legend-dot';
      dot.style.background = item.color || PALETTE[i % PALETTE.length];
      const label = document.createElement('span');
      label.textContent = item.label;
      const val = document.createElement('span');
      val.className = 'val';
      val.textContent = item.value;
      row.appendChild(dot); row.appendChild(label); row.appendChild(val);
      legend.appendChild(row);
    });
    box.appendChild(legend);
    container.appendChild(box);
  }

  /** labels: [string]; series: [{name, values:[number], color?}] - grouped vertical bars. */
  function bars(container, labels, series, options) {
    options = options || {};
    container.innerHTML = '';
    const max = Math.max.apply(null, [0].concat.apply([], series.map(function (s) { return s.values; })));
    if (!labels.length || max === 0) { emptyState(container, options.emptyText); return; }

    const W = 640, H = 240, padL = 34, padR = 8, padT = 12, padB = 34;
    const innerW = W - padL - padR, innerH = H - padT - padB;
    const niceMax = Math.max(4, Math.ceil(max / 4) * 4);
    const root = svg('svg', { viewBox: '0 0 ' + W + ' ' + H, width: '100%', role: 'img', 'aria-label': options.title || 'Bar chart' }, container);
    root.style.maxHeight = '280px';

    for (let t = 0; t <= 4; t++) {
      const y = padT + innerH - (innerH * t / 4);
      svg('line', { x1: padL, x2: W - padR, y1: y, y2: y, stroke: '#e8edf5', 'stroke-width': 1 }, root);
      text(root, { x: padL - 6, y: y + 4, 'text-anchor': 'end', 'font-size': 11, fill: '#64748b' }, Math.round(niceMax * t / 4));
    }

    const groupW = innerW / labels.length;
    const barW = Math.min(26, (groupW - 8) / series.length);
    labels.forEach(function (label, i) {
      const gx = padL + i * groupW + (groupW - barW * series.length) / 2;
      series.forEach(function (s, j) {
        const v = s.values[i] || 0;
        const h = innerH * v / niceMax;
        const rect = svg('rect', {
          x: gx + j * barW, y: padT + innerH - h, width: Math.max(barW - 3, 2), height: h, rx: 4,
          fill: s.color || PALETTE[j % PALETTE.length]
        }, root);
        const title = svg('title', {}, rect);
        title.textContent = s.name + ' \u2013 ' + label + ': ' + v;
      });
      if (labels.length <= 12 || i % 2 === 0) {
        text(root, { x: padL + i * groupW + groupW / 2, y: H - 12, 'text-anchor': 'middle', 'font-size': 11, fill: '#64748b' }, label);
      }
    });

    if (series.length > 1) {
      const legend = document.createElement('div');
      legend.className = 'bar-legend';
      series.forEach(function (s, j) {
        const span = document.createElement('span');
        const dot = document.createElement('i');
        dot.className = 'legend-dot';
        dot.style.background = s.color || PALETTE[j % PALETTE.length];
        span.appendChild(dot);
        span.appendChild(document.createTextNode(s.name));
        legend.appendChild(span);
      });
      container.appendChild(legend);
    }
  }

  /** rows: [{label, used, total}] - horizontal meters. */
  function meters(container, rows, options) {
    options = options || {};
    container.innerHTML = '';
    if (!rows.length) { emptyState(container, options.emptyText); return; }
    rows.forEach(function (row) {
      const pct = row.total ? Math.round(row.used * 100 / row.total) : 0;
      const wrap = document.createElement('div');
      wrap.className = 'meter';
      const top = document.createElement('div');
      top.className = 'meter-top';
      const left = document.createElement('span');
      left.textContent = row.label;
      const right = document.createElement('b');
      right.textContent = options.rightText ? options.rightText(row, pct) : row.used + ' / ' + row.total + ' (' + pct + '%)';
      top.appendChild(left); top.appendChild(right);
      const bar = document.createElement('div');
      bar.className = 'meter-bar';
      const fill = document.createElement('div');
      fill.className = 'meter-fill' + (pct >= 100 ? ' full' : pct >= 80 ? ' warn' : '');
      fill.style.width = pct + '%';
      bar.appendChild(fill);
      wrap.appendChild(top); wrap.appendChild(bar);
      container.appendChild(wrap);
    });
  }

  window.Charts = { donut: donut, bars: bars, meters: meters, PALETTE: PALETTE };
})();
