// Sidebar (towns by biome or kit, overlays), toolbar (time presets, panels) and the run header (checks, warnings).
var BCV = globalThis.BCV = globalThis.BCV || {};

BCV.controls = (function () {
  var OVERLAYS = [
    ['limits', 'Caps and limits', 'Storage cap, population cap, food ceiling, work unit cap (up to 4 towns)'],
    ['targets', 'Buy and sell targets', 'Reserve targets of a stock (up to 4 towns)'],
    ['escrow', 'Escrow', 'Goods held for open auctions (up to 4 towns)'],
    ['global', 'Global price', 'The world price beside each town\'s own'],
    ['research', 'Research markers', 'When each selected town bought research'],
    ['events', 'Run events', 'Save-and-reload point and failed hard checks']
  ];

  function el(tag, cls, text) {
    var node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text !== undefined) node.textContent = text;
    return node;
  }

  function sidebar(root, store) {
    var state = store.get();
    var data = state.data;
    root.innerHTML = '';
    var head = el('h3', '', 'Towns');
    root.appendChild(head);
    var row = el('div', 'row');
    var all = el('button', '', 'All');
    all.onclick = function () { select(store, data.towns.map(function (t) { return t.index; })); };
    var none = el('button', '', 'None');
    none.onclick = function () { select(store, []); };
    var by = el('select');
    by.title = 'Group towns by';
    [['biome', 'by biome'], ['kit', 'by kit']].forEach(function (o) {
      var option = new Option(o[1], o[0]);
      option.selected = state.groupBy === o[0];
      by.appendChild(option);
    });
    by.onchange = function () { store.set({ groupBy: by.value }); };
    row.append(all, none, by);
    root.appendChild(row);
    var search = el('input');
    search.type = 'search';
    search.placeholder = 'Filter towns…';
    search.style.marginTop = '6px';
    root.appendChild(search);
    var list = el('div');
    root.appendChild(list);

    function drawList() {
      list.innerHTML = '';
      var filter = search.value.trim().toLowerCase();
      data.groups(state.groupBy).forEach(function (group) {
        var members = group.towns.filter(function (t) {
          var town = data.towns[t];
          return !filter || town.name.toLowerCase().indexOf(filter) >= 0 || (town.kit || '').toLowerCase().indexOf(filter) >= 0;
        });
        if (!members.length) return;
        var title = el('div', 'group', group.name + ' (' + members.length + ')');
        title.title = 'Show only this group';
        title.onclick = function () { select(store, members); };
        list.appendChild(title);
        members.forEach(function (t) {
          var town = data.towns[t];
          var label = el('label', 'town');
          var box = el('input');
          box.type = 'checkbox';
          box.dataset.townIndex = String(t);
          box.checked = !!store.get().selected[t];
          box.onchange = function () {
            var selected = Object.assign({}, store.get().selected);
            if (box.checked) selected[t] = true;
            else delete selected[t];
            store.set({ selected: selected });
          };
          var swatch = el('span', 'swatch');
          swatch.style.background = state.colours[t];
          var name = el('span', '', town.name);
          name.title = 'Alt-click: show only this town';
          label.onclick = function (e) {
            if (e.altKey) {
              e.preventDefault();
              select(store, [t]);
            }
          };
          label.append(box, swatch, name, el('span', 'kit', state.groupBy === 'kit'
            ? (town.biome || '').replace(/^minecraft:/, '') : town.kit || ''));
          list.appendChild(label);
        });
      });
    }
    search.oninput = drawList;
    drawList();

    root.appendChild(el('h3', '', 'Overlays'));
    OVERLAYS.forEach(function (o) {
      var label = el('label', 'opt');
      label.title = o[2];
      var box = el('input');
      box.type = 'checkbox';
      box.checked = !!state.overlays[o[0]];
      box.onchange = function () {
        var overlays = Object.assign({}, store.get().overlays);
        overlays[o[0]] = box.checked;
        store.set({ overlays: overlays });
      };
      label.append(box, document.createTextNode(' ' + o[1]));
      root.appendChild(label);
    });
  }

  function select(store, indices) {
    var selected = {};
    indices.forEach(function (i) { selected[i] = true; });
    store.set({ selected: selected });
  }

  function toolbar(root, store) {
    var state = store.get();
    root.innerHTML = '';
    root.appendChild(el('span', 'label', 'Show'));
    BCV.time.PRESETS.forEach(function (p) {
      var runSpan = state.full[1] - state.full[0];
      if (isFinite(p.hours) && p.hours >= runSpan) return;
      var button = el('button', '', p.label);
      var target = BCV.time.preset(p.hours, state.full[0], state.full[1]);
      if (Math.abs(state.view[0] - target[0]) < 1e-6 && Math.abs(state.view[1] - target[1]) < 1e-6) {
        button.className = 'active';
      }
      button.title = isFinite(p.hours) ? 'The last ' + p.label + ' of the run' : 'The whole run';
      button.onclick = function () { store.set({ view: target }); };
      root.appendChild(button);
    });
    root.appendChild(el('span', 'label', BCV.time.label(state.view[0], state.view[1] - state.view[0]) + ' – ' +
      BCV.time.label(state.view[1], state.view[1] - state.view[0]) + ' of ' + BCV.time.label(state.full[1]) +
      ' (production hours)'));
    var spacer = el('span');
    spacer.style.flex = '1';
    root.appendChild(spacer);
    if (state.panels.length < 4) {
      var add = el('button', '', '+ Panel');
      add.title = 'Stack another chart with the same time axis';
      add.onclick = function () {
        var panels = store.get().panels.slice();
        var last = panels[panels.length - 1];
        panels.push({ category: last.category, metric: last.metric });
        store.set({ panels: panels });
      };
      root.appendChild(add);
    }
  }

  function header(store) {
    var data = store.get().data;
    var meta = data.meta;
    var bits = [];
    if (meta.profile) bits.push(meta.profile);
    if (meta.source) bits.push(meta.source);
    var long = BCV.time.label(meta.hours);
    var short = BCV.format.number(meta.hours) + 'h';
    bits.push(long === short ? long : long + ' (' + short + ')');
    document.getElementById('run-title').textContent = bits.join(' · ');
    var checks = data.raw.checks || [];
    var failed = checks.filter(function (c) { return !c.passed; });
    var warnings = data.raw.warnings || [];
    var badges = document.getElementById('run-badges');
    badges.innerHTML = '';
    var checkBadge = el('span', 'badge ' + (failed.length ? 'bad' : 'ok'),
      (checks.length - failed.length) + '/' + checks.length + ' checks pass');
    badges.appendChild(checkBadge);
    badges.appendChild(el('span', 'badge ' + (warnings.length ? 'warn' : ''), warnings.length + ' warnings'));
    badges.appendChild(el('span', 'badge', 'T=' + BCV.format.number(meta.timeScale)));
    if (meta.seed) badges.appendChild(el('span', 'badge', 'seed ' + meta.seed));
    badges.appendChild(el('span', 'badge', data.towns.length + ' towns'));
    [checkBadge].forEach(function (b) {
      b.style.cursor = 'pointer';
      b.onclick = function () { document.getElementById('run-details').open = true; };
    });

    var body = document.getElementById('run-body');
    var esc = BCV.format.escape;
    var html = '<table><tr><th>Check</th><th></th><th>Detail</th></tr>';
    checks.forEach(function (c) {
      html += '<tr><td>' + esc(c.name) + '</td><td class="' + (c.passed ? 'pass">pass' : 'fail">FAIL') + '</td><td>' +
        esc(c.detail) + '</td></tr>';
    });
    html += '</table>';
    if (warnings.length) {
      html += '<h4>Warnings</h4><ul>' + warnings.map(function (w) { return '<li>' + esc(w) + '</li>'; }).join('') + '</ul>';
    }
    html += '<h4>Run settings</h4><table>';
    Object.keys(meta.run || {}).forEach(function (k) {
      html += '<tr><td class="muted">' + esc(k) + '</td><td>' + esc(meta.run[k]) + '</td></tr>';
    });
    html += '</table><h4>Metrics</h4><input type="search" id="metric-filter" placeholder="Filter metrics…" style="width:300px">' +
      '<table id="metric-table"></table>';
    body.innerHTML = html;
    var filter = document.getElementById('metric-filter');
    var table = document.getElementById('metric-table');
    function drawMetrics() {
      var f = filter.value.trim().toLowerCase();
      var metrics = data.raw.metrics || {};
      table.innerHTML = Object.keys(metrics).filter(function (k) { return !f || k.toLowerCase().indexOf(f) >= 0; })
        .slice(0, 400).map(function (k) {
          return '<tr><td>' + esc(k) + '</td><td class="num">' + BCV.format.number(metrics[k]) + '</td></tr>';
        }).join('');
    }
    filter.oninput = drawMetrics;
    drawMetrics();
  }

  /** Completions and stalled hours of each recipe, for the selected towns. */
  function recipes(root, store) {
    var state = store.get();
    var data = state.data;
    var towns = BCV.panels.selectedTowns(state);
    var all = data.raw.recipes || [];
    var names = {};
    towns.forEach(function (t) { Object.keys(all[t] || {}).forEach(function (r) { names[r] = true; }); });
    var recipes = Object.keys(names).sort();
    var ticksPerHour = data.meta.ticksPerHour || 72000;
    var esc = BCV.format.escape;
    if (!towns.length || !recipes.length) {
      root.innerHTML = '<span class="muted">No recipes for the selected towns.</span>';
      return;
    }
    var html = '<table><tr><th>Recipe</th>' + towns.map(function (t) {
      return '<th style="color:' + state.colours[t] + '">' + esc(data.towns[t].name) + '</th>';
    }).join('') + '</tr>';
    recipes.forEach(function (r) {
      html += '<tr><td>' + esc(r) + '</td>' + towns.map(function (t) {
        var entry = (all[t] || {})[r];
        if (!entry) return '<td class="num muted">–</td>';
        var stalled = entry[1] / ticksPerHour;
        return '<td class="num">' + BCV.format.number(entry[0]) + ' runs' +
          (stalled > 0 ? ' <span class="muted">· ' + BCV.time.label(stalled) + ' stalled</span>' : '') + '</td>';
      }).join('') + '</tr>';
    });
    root.innerHTML = html + '</table>';
  }

  function syncSelected(root, store) {
    var selected = store.get().selected;
    var boxes = root.querySelectorAll('input[type="checkbox"][data-town-index]');
    for (var i = 0; i < boxes.length; i++) {
      var idx = Number(boxes[i].dataset.townIndex);
      boxes[i].checked = !!selected[idx];
    }
  }

  return { sidebar: sidebar, syncSelected: syncSelected, toolbar: toolbar, header: header, recipes: recipes };
})();
