// The X axis: production hours (hours of play at default pace), shown as m / h / d.
var BCV = globalThis.BCV = globalThis.BCV || {};

BCV.time = (function () {
  var MINUTE = 1 / 60;
  // Candidate tick steps in hours, smallest first.
  var STEPS = [MINUTE, 2 * MINUTE, 5 * MINUTE, 10 * MINUTE, 15 * MINUTE, 30 * MINUTE, 1, 2, 3, 6, 12, 24, 48, 72,
    168, 336, 720, 1440];
  var PRESETS = [
    { label: '1h', hours: 1 }, { label: '6h', hours: 6 }, { label: '1d', hours: 24 }, { label: '3d', hours: 72 },
    { label: '7d', hours: 168 }, { label: 'All', hours: Infinity }
  ];

  /**
   * Hours as text. Spans up to 6 h read in minutes and hours ("1h 30m"), longer ones in hours and days
   * ("2d 12h"); `span` is the visible range, which picks the style.
   */
  function label(hours, span) {
    if (hours === null || hours === undefined || !isFinite(hours)) return '–';
    var negative = hours < 0;
    var h = Math.abs(hours);
    var text;
    if (span === undefined) span = h;
    if (span <= 6) {
      var minutes = Math.round(h * 60);
      var wholeHours = Math.floor(minutes / 60);
      var rest = minutes - wholeHours * 60;
      text = wholeHours === 0 ? rest + 'm' : rest === 0 ? wholeHours + 'h' : wholeHours + 'h ' + rest + 'm';
    } else {
      var totalHours = Math.round(h);
      var days = Math.floor(totalHours / 24);
      var hoursLeft = totalHours - days * 24;
      if (days === 0) text = hoursLeft + 'h';
      else if (hoursLeft === 0) text = days + 'd';
      else if (span > 24 * 20) text = trim((h / 24).toFixed(1)) + 'd';
      else text = days + 'd ' + hoursLeft + 'h';
    }
    return (negative ? '-' : '') + text;
  }

  function trim(text) {
    return text.replace(/\.0$/, '');
  }

  /** Tick positions (hours) for [min, max] with about `target` labels. */
  function ticks(min, max, target) {
    var span = max - min;
    if (!(span > 0)) return [min];
    var wanted = span / Math.max(1, target || 6);
    var step = STEPS[STEPS.length - 1];
    for (var i = 0; i < STEPS.length; i++) {
      if (STEPS[i] >= wanted) {
        step = STEPS[i];
        break;
      }
    }
    if (wanted > step) step = Math.ceil(wanted / 720) * 720;
    var out = [];
    var first = Math.ceil(min / step - 1e-9) * step;
    for (var t = first; t <= max + 1e-9; t += step) out.push(Math.round(t * 1e6) / 1e6);
    return out;
  }

  /** The visible window for a preset: the last `hours` of the run, or all of it. */
  function preset(hours, runStart, runEnd) {
    if (!isFinite(hours) || hours >= runEnd - runStart) return [runStart, runEnd];
    return [runEnd - hours, runEnd];
  }

  /** Index of the point at or before `hours` in a sorted array (0 when before the first). */
  function indexAt(sorted, hours) {
    var lo = 0;
    var hi = sorted.length - 1;
    if (hi < 0) return -1;
    if (hours <= sorted[0]) return 0;
    if (hours >= sorted[hi]) return hi;
    while (hi - lo > 1) {
      var mid = (lo + hi) >> 1;
      if (sorted[mid] <= hours) lo = mid;
      else hi = mid;
    }
    return hours - sorted[lo] <= sorted[hi] - hours ? lo : hi;
  }

  return { label: label, ticks: ticks, preset: preset, indexAt: indexAt, PRESETS: PRESETS };
})();
