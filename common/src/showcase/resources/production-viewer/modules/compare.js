// Compare with another run: load its viewer (or JSON), overlay it dashed, and list the metrics that moved most.
var BCV = globalThis.BCV = globalThis.BCV || {};

BCV.compare = (function () {
  /** Metrics in both runs, biggest relative change first: [{key, a, b, delta, percent}]. */
  function diff(metricsA, metricsB) {
    var rows = [];
    Object.keys(metricsA || {}).forEach(function (key) {
      if (!metricsB || !(key in metricsB)) return;
      var a = metricsA[key];
      var b = metricsB[key];
      if (typeof a !== 'number' || typeof b !== 'number') return;
      var delta = b - a;
      var percent = a === 0 ? (b === 0 ? 0 : Infinity) : delta / Math.abs(a) * 100;
      rows.push({ key: key, a: a, b: b, delta: delta, percent: percent });
    });
    rows.sort(function (x, y) {
      var px = Math.abs(x.percent);
      var py = Math.abs(y.percent);
      if (px !== py) return py - px;
      return x.key < y.key ? -1 : 1;
    });
    return rows;
  }

  function attach(store) {
    var input = document.getElementById('compare-file');
    var clear = document.getElementById('compare-clear');
    input.onchange = function () {
      if (input.files && input.files[0]) load(store, input.files[0]);
      input.value = '';
    };
    clear.onclick = function () { store.set({ compare: null }); };
    var hint = document.getElementById('drop-hint');
    window.addEventListener('dragover', function (e) {
      e.preventDefault();
      hint.hidden = false;
    });
    hint.addEventListener('dragleave', function () { hint.hidden = true; });
    window.addEventListener('drop', function (e) {
      e.preventDefault();
      hint.hidden = true;
      var file = e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files[0];
      if (file) load(store, file);
    });
  }

  function load(store, file) {
    var reader = new FileReader();
    reader.onload = function () {
      try {
        var dataset = new BCV.data.Dataset(BCV.data.extract(String(reader.result)), 'B');
        dataset.fileName = file.name;
        store.set({ compare: dataset });
      } catch (err) {
        alert('Could not read ' + file.name + ': ' + err.message);
      }
    };
    reader.readAsText(file);
  }

  function render(store) {
    var state = store.get();
    var details = document.getElementById('compare-details');
    var clear = document.getElementById('compare-clear');
    if (!state.compare) {
      details.hidden = true;
      clear.hidden = true;
      return;
    }
    details.hidden = false;
    clear.hidden = false;
    var esc = BCV.format.escape;
    var rows = diff(state.data.raw.metrics, state.compare.raw.metrics);
    var matched = state.data.towns.filter(function (t) { return state.compare.townByName[t.name] !== undefined; }).length;
    var html = '<p class="muted">A: this run · B (dashed): ' + esc(state.compare.fileName || 'other run') + ' · ' +
      matched + ' of ' + state.data.towns.length + ' towns matched by name. Showing changed metrics, largest first.</p>' +
      '<table><tr><th>Metric</th><th>A</th><th>B</th><th>B − A</th><th>%</th></tr>';
    rows.filter(function (r) { return r.delta !== 0; }).slice(0, 60).forEach(function (r) {
      html += '<tr><td>' + esc(r.key) + '</td><td class="num">' + BCV.format.number(r.a) + '</td><td class="num">' +
        BCV.format.number(r.b) + '</td><td class="num">' + BCV.format.number(r.delta) + '</td><td class="num">' +
        (isFinite(r.percent) ? BCV.format.number(r.percent) + '%' : 'new') + '</td></tr>';
    });
    document.getElementById('compare-body').innerHTML = html + '</table>';
    details.open = true;
  }

  return { diff: diff, attach: attach, render: render };
})();
