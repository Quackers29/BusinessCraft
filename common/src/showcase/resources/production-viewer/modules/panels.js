// Chart panels: what each category draws (lines, overlays, markers) and the stacked panel list with a shared X axis.
var BCV = globalThis.BCV = globalThis.BCV || {};

BCV.panels = (function () {
  var CATEGORIES = [
    { id: 'stats', label: 'Town stats' },
    { id: 'stock', label: 'Stock' },
    { id: 'use', label: 'Use per hour' },
    { id: 'price', label: 'Prices' },
    { id: 'auctions', label: 'Auctions' },
    { id: 'auctionPrice', label: 'Auction price' }
  ];
  /** Stats drawn with a limit: the limit's stat id. */
  var STAT_LIMITS = { pop: ['pop_cap', 'food_ceiling'], wu: ['wu_cap'], tourists: ['tourist_cap'] };
  var MAX_OVERLAY_TOWNS = 4;

  /** The metrics a category offers for this run: [{id, label}]. */
  function metrics(data, category) {
    if (category === 'stats') {
      return data.stats.filter(function (s) { return data.hasKey('stat:' + s.id); })
        .map(function (s) { return { id: s.id, label: s.label }; });
    }
    if (category === 'auctions' || category === 'auctionPrice') {
      return data.auctionResources().map(function (id) { return { id: id, label: data.resourceName(id) }; });
    }
    var kind = category;
    return data.resources.filter(function (r) {
      return data.hasKey(kind + ':' + r.id) || (category === 'price' && data.globalSeries('price:' + r.id));
    }).map(function (r) { return { id: r.id, label: r.name }; });
  }

  function unit(data, panel) {
    switch (panel.category) {
      case 'stats': return data.stat(panel.metric).unit;
      case 'use': return '/h';
      case 'price':
      case 'auctionPrice': return 'em';
      default: return '';
    }
  }

  function title(data, panel) {
    var metric = panel.category === 'stats' ? data.stat(panel.metric).label : data.resourceName(panel.metric);
    var category = CATEGORIES.filter(function (c) { return c.id === panel.category; })[0];
    return panel.category === 'stats' ? metric : metric + ' · ' + (category ? category.label.toLowerCase() : '');
  }

  /** Lines and markers of one panel for the current state. */
  function model(state, panel) {
    var data = state.data;
    var compare = state.compare;
    var towns = selectedTowns(state);
    var lines = [];
    var overlays = state.overlays;
    var few = towns.length <= MAX_OVERLAY_TOWNS;

    function townLine(dataset, townIndex, key, colour, label, style) {
      var ys = dataset.series(townIndex, key);
      if (!ys) return;
      var line = { label: label, colour: colour, xs: dataset.hours, ys: ys };
      for (var k in style || {}) line[k] = style[k];
      lines.push(line);
    }

    function eachTown(key, styleFor) {
      towns.forEach(function (t) {
        var town = data.towns[t];
        var colour = state.colours[t];
        townLine(data, t, key, colour, town.name, styleFor ? styleFor(0) : null);
        if (compare && compare.townByName[town.name] !== undefined) {
          townLine(compare, compare.townByName[town.name], key, colour, town.name + ' (B)',
            { dash: [6, 4], alpha: 0.75 });
        }
      });
    }

    function overlayFor(key, label, dash, width) {
      if (!few) return;
      towns.forEach(function (t) {
        townLine(data, t, key, state.colours[t], data.towns[t].name + ' ' + label,
          { dash: dash, width: width || 1, alpha: 0.6, overlay: true });
      });
    }

    switch (panel.category) {
      case 'stats':
        eachTown('stat:' + panel.metric);
        if (overlays.limits) {
          (STAT_LIMITS[panel.metric] || []).forEach(function (limit, i) {
            overlayFor('stat:' + limit, data.stat(limit).label.toLowerCase(), i === 0 ? [5, 4] : [2, 3]);
          });
        }
        break;
      case 'stock':
        eachTown('stock:' + panel.metric);
        if (overlays.limits) overlayFor('cap:' + panel.metric, 'cap', [8, 4]);
        if (overlays.targets) {
          overlayFor('buyAt:' + panel.metric, 'buy target', [3, 3]);
          overlayFor('sellAt:' + panel.metric, 'sell target', [1, 3], 1.4);
        }
        if (overlays.escrow) overlayFor('escrow:' + panel.metric, 'escrow', [10, 3, 2, 3]);
        break;
      case 'use':
        eachTown('use:' + panel.metric);
        break;
      case 'price':
        eachTown('price:' + panel.metric);
        if (overlays.global) {
          [[data, 'Global price', []], [compare, 'Global price (B)', [6, 4]]].forEach(function (entry) {
            if (!entry[0]) return;
            var ys = entry[0].globalSeries('price:' + panel.metric);
            if (ys) lines.push({ label: entry[1], colour: '#ffffff', xs: entry[0].globalHours, ys: ys, width: 2.2,
              dash: entry[2] });
          });
        }
        break;
      case 'auctions':
      case 'auctionPrice':
        var fields = panel.category === 'auctions'
          ? [['listed', 'Listed', '#8fdbff'], ['won', 'Won', '#8fdb9a'], ['unsold', 'Unsold', '#f0a3a3']]
          : [['price', 'Mean winning bid', '#ffd56a']];
        [[data, '', []], [compare, ' (B)', [6, 4]]].forEach(function (entry) {
          if (!entry[0]) return;
          fields.forEach(function (f) {
            var ys = entry[0].auctionSeries(panel.metric, f[0]);
            if (ys) lines.push({ label: f[1] + entry[1], colour: f[2], xs: entry[0].hours, ys: ys, dash: entry[2] });
          });
        });
        break;
    }
    return { lines: lines, markers: markers(state, towns), unit: unit(data, panel) };
  }

  function markers(state, towns) {
    var out = [];
    var selected = {};
    towns.forEach(function (t) { selected[t] = true; });
    state.data.markers.forEach(function (m) {
      if (m.kind === 'research') {
        if (state.overlays.research && selected[m.town]) {
          out.push({ hours: m.hours, colour: state.colours[m.town], label: state.data.towns[m.town].name + ': ' + m.label });
        }
      } else if (state.overlays.events) {
        out.push({ hours: m.hours, colour: m.kind === 'check' ? '#f0a3a3' : '#8fdbff',
          label: (m.kind === 'check' ? 'check failed: ' : '') + m.label });
      }
    });
    return out;
  }

  function selectedTowns(state) {
    var out = [];
    for (var i = 0; i < state.data.towns.length; i++) if (state.selected[i]) out.push(i);
    return out;
  }

  /** Builds the panel list in `root`; returns the charts so callers can redraw them. */
  function build(root, store) {
    var state = store.get();
    root.innerHTML = '';
    var charts = [];
    state.panels.forEach(function (panel, index) {
      var box = document.createElement('section');
      box.className = 'panel';
      var head = document.createElement('header');
      var category = document.createElement('select');
      CATEGORIES.forEach(function (c) {
        if (metrics(state.data, c.id).length === 0) return;
        var option = new Option(c.label, c.id);
        option.selected = c.id === panel.category;
        category.appendChild(option);
      });
      var metric = document.createElement('select');
      var options = metrics(state.data, panel.category);
      options.forEach(function (m) {
        var option = new Option(m.label, m.id);
        option.selected = m.id === panel.metric;
        metric.appendChild(option);
      });
      category.onchange = function () {
        var first = metrics(state.data, category.value)[0];
        replace(store, index, { category: category.value, metric: first ? first.id : '' });
      };
      metric.onchange = function () {
        replace(store, index, { category: panel.category, metric: metric.value });
      };
      var name = document.createElement('span');
      name.className = 'name';
      name.textContent = title(state.data, panel);
      var unitLabel = document.createElement('span');
      unitLabel.className = 'unit';
      unitLabel.textContent = unit(state.data, panel) ? '(' + unit(state.data, panel) + ')' : '';
      var spacer = document.createElement('span');
      spacer.className = 'spacer';
      head.append(name, unitLabel, spacer, category, metric);
      if (state.panels.length > 1) {
        var remove = document.createElement('button');
        remove.textContent = '✕';
        remove.title = 'Remove this panel';
        remove.onclick = function () {
          var panels = store.get().panels.slice();
          panels.splice(index, 1);
          store.set({ panels: panels });
        };
        head.appendChild(remove);
      }
      box.appendChild(head);
      root.appendChild(box);
      var height = state.panels.length === 1 ? Math.max(320, window.innerHeight - 300) : state.panels.length === 2 ? 300 : 230;
      var chart = new BCV.Chart(box, {
        view: function () { return store.get().view; },
        full: function () { return store.get().full; },
        setView: function (v) { store.set({ view: v }); },
        hover: function () { return store.get().hover; },
        setHover: function (h) { store.set({ hover: h }); }
      }, height);
      chart.panel = panel;
      charts.push(chart);
    });
    charts.forEach(function (chart) { chart.render(model(store.get(), chart.panel)); });
    return charts;
  }

  function replace(store, index, panel) {
    var panels = store.get().panels.slice();
    panels[index] = panel;
    store.set({ panels: panels });
  }

  return { CATEGORIES: CATEGORIES, metrics: metrics, model: model, build: build, selectedTowns: selectedTowns };
})();
