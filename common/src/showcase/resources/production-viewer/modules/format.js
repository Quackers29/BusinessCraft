// Number formatting, units and the town colour palette.
var BCV = globalThis.BCV = globalThis.BCV || {};

BCV.format = (function () {
  /** A value for axes and tooltips: thousands grouped, at most 3 decimals, k/M for big numbers. */
  function number(value, compact) {
    if (value === null || value === undefined || Number.isNaN(value)) return '–';
    var abs = Math.abs(value);
    if (compact && abs >= 1e6) return trim((value / 1e6).toFixed(abs >= 1e7 ? 1 : 2)) + 'M';
    if (compact && abs >= 1e4) return trim((value / 1e3).toFixed(abs >= 1e5 ? 0 : 1)) + 'k';
    var decimals = abs >= 100 ? 0 : abs >= 10 ? 1 : abs >= 1 ? 2 : 3;
    var text = trim(value.toFixed(decimals));
    var parts = text.split('.');
    parts[0] = parts[0].replace(/\B(?=(\d{3})+(?!\d))/g, ',');
    return parts.join('.');
  }

  function trim(text) {
    return text.indexOf('.') < 0 ? text : text.replace(/0+$/, '').replace(/\.$/, '');
  }

  function withUnit(value, unit) {
    var text = number(value, false);
    if (!unit) return text;
    return unit === '%' ? text + '%' : text + ' ' + unit;
  }

  // Distinct on the dark background; the first ones are the most separable.
  var PALETTE = ['#ffd56a', '#8fdbff', '#8fdb9a', '#f0a3a3', '#c9a0ff', '#ffa65c', '#5ce1c6', '#ff7eb6',
    '#b5e55c', '#7ea6ff', '#e0c9a6', '#ff5c5c', '#a0f0ff', '#d6ff7e', '#ffc3e6', '#9fa8ff'];

  function colour(index) {
    if (index < PALETTE.length) return PALETTE[index];
    var hue = (index * 137.508) % 360; // golden angle
    return 'hsl(' + hue.toFixed(0) + ',70%,68%)';
  }

  function escape(text) {
    return String(text).replace(/[&<>"]/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c];
    });
  }

  return { number: number, withUnit: withUnit, colour: colour, escape: escape };
})();
