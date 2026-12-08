// The view in the page address (#panels=stock:food,price:food&towns=A,B&view=10-50&overlays=limits,global),
// so a view can be bookmarked, shared or opened straight from a script.
var BCV = globalThis.BCV = globalThis.BCV || {};

BCV.hash = (function () {
  function parse(hash) {
    var out = {};
    String(hash || '').replace(/^#/, '').split('&').forEach(function (part) {
      if (!part) return;
      var at = part.indexOf('=');
      var key = decodeURIComponent(at < 0 ? part : part.slice(0, at));
      out[key] = at < 0 ? '' : decodeURIComponent(part.slice(at + 1));
    });
    return out;
  }

  /** The state patch a hash asks for, checked against the run: unknown towns, panels or overlays are dropped. */
  function patch(hash, state) {
    var p = parse(hash);
    var data = state.data;
    var out = {};
    if (p.panels) {
      var panels = p.panels.split(',').map(function (spec) {
        var at = spec.indexOf(':');
        return { category: spec.slice(0, at), metric: spec.slice(at + 1) };
      }).filter(function (panel) {
        return BCV.panels.metrics(data, panel.category).some(function (m) { return m.id === panel.metric; });
      }).slice(0, 4);
      if (panels.length) out.panels = panels;
    }
    if (p.towns !== undefined) {
      var selected = {};
      p.towns.split(',').forEach(function (name) {
        if (data.townByName[name] !== undefined) selected[data.townByName[name]] = true;
      });
      out.selected = selected;
    }
    if (p.view) {
      var range = p.view.split('-').map(Number);
      if (range.length === 2 && range[1] > range[0]) {
        out.view = [Math.max(state.full[0], range[0]), Math.min(state.full[1], range[1])];
      }
    }
    if (p.overlays !== undefined) {
      var overlays = {};
      Object.keys(state.overlays).forEach(function (k) { overlays[k] = false; });
      p.overlays.split(',').forEach(function (k) { if (k in overlays) overlays[k] = true; });
      out.overlays = overlays;
    }
    if (p.group === 'kit' || p.group === 'biome') out.groupBy = p.group;
    return out;
  }

  function build(state) {
    var data = state.data;
    var parts = [];
    parts.push('panels=' + state.panels.map(function (p) { return p.category + ':' + p.metric; }).join(','));
    var names = [];
    data.towns.forEach(function (t) { if (state.selected[t.index]) names.push(t.name); });
    if (names.length !== data.towns.length) parts.push('towns=' + names.map(encodeURIComponent).join(','));
    if (state.view[0] !== state.full[0] || state.view[1] !== state.full[1]) {
      parts.push('view=' + (+state.view[0].toFixed(4)) + '-' + (+state.view[1].toFixed(4)));
    }
    parts.push('overlays=' + Object.keys(state.overlays).filter(function (k) { return state.overlays[k]; }).join(','));
    if (state.groupBy !== 'biome') parts.push('group=' + state.groupBy);
    return '#' + parts.join('&');
  }

  function read(hash, store) {
    store.set(patch(hash, store.get()));
  }

  function write(store) {
    var next = build(store.get());
    if (typeof history !== 'undefined' && history.replaceState && location.hash !== next) {
      history.replaceState(null, '', next);
    }
  }

  return { parse: parse, patch: patch, build: build, read: read, write: write };
})();
