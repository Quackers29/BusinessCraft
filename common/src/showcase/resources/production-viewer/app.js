// Wiring: reads the embedded run, sets up the state and redraws what each change touches.
(function () {
  if (typeof document === 'undefined') return;
  var data = new BCV.data.Dataset(JSON.parse(document.getElementById('sim-data').textContent), 'A');
  var hours = data.hours;
  var full = [hours.length ? hours[0] : 0, hours.length ? Math.max(hours[hours.length - 1], hours[0] + 1 / 60) : 1];
  var colours = data.towns.map(function (t, i) { return BCV.format.colour(i); });
  var selected = {};
  data.towns.forEach(function (t) { selected[t.index] = true; });
  var firstStat = BCV.panels.metrics(data, 'stats')[0];
  var store = new BCV.Store({
    data: data,
    compare: null,
    colours: colours,
    selected: selected,
    groupBy: 'biome',
    overlays: { limits: true, targets: true, escrow: false, global: true, research: false, events: true },
    panels: [{ category: 'stats', metric: firstStat ? firstStat.id : 'pop' }],
    full: full,
    view: full.slice(),
    hover: null
  });

  BCV.hash.read(location.hash, store);
  var charts = [];
  function rebuildPanels() {
    charts.forEach(function (chart) { chart.destroy(); });
    charts = BCV.panels.build(document.getElementById('panels'), store);
  }
  function redraw() {
    charts.forEach(function (chart) { chart.render(BCV.panels.model(store.get(), chart.panel)); });
  }

  BCV.controls.header(store);
  BCV.controls.sidebar(document.getElementById('sidebar'), store);
  BCV.controls.toolbar(document.getElementById('toolbar'), store);
  BCV.controls.recipes(document.getElementById('recipes-body'), store);
  BCV.compare.attach(store);
  rebuildPanels();

  store.subscribe(function (changed) {
    if (changed.length !== 1 || changed[0] !== 'hover') BCV.hash.write(store);
    var has = function (k) { return changed.indexOf(k) >= 0; };
    if (has('groupBy')) BCV.controls.sidebar(document.getElementById('sidebar'), store);
    if (has('selected')) {
      if (!has('groupBy')) BCV.controls.syncSelected(document.getElementById('sidebar'), store);
      BCV.controls.recipes(document.getElementById('recipes-body'), store);
    }
    if (has('view') || has('panels')) BCV.controls.toolbar(document.getElementById('toolbar'), store);
    if (has('compare')) BCV.compare.render(store);
    if (has('panels')) {
      rebuildPanels();
      return;
    }
    if (has('selected') || has('overlays') || has('compare')) {
      redraw();
      return;
    }
    if (has('view') || has('hover')) charts.forEach(function (chart) { chart.draw(); });
  });

  var resizeTimer = null;
  window.addEventListener('resize', function () {
    clearTimeout(resizeTimer);
    resizeTimer = setTimeout(rebuildPanels, 120);
  });
})();
