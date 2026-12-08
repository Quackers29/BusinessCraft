// A Canvas2D line chart over production hours: crisp on high-DPI screens, drag-zoom, wheel zoom, shift-drag pan,
// a shared crosshair and a tooltip listing every line at the cursor.
var BCV = globalThis.BCV = globalThis.BCV || {};

BCV.Chart = (function () {
  var PAD = { left: 62, right: 14, top: 10, bottom: 24 };

  /**
   * @param parent element to draw in
   * @param hooks  { view(): [x0, x1], full(): [a, b], setView([x0, x1]), hover(): hours|null, setHover(h) }
   */
  function Chart(parent, hooks, height) {
    this.hooks = hooks;
    this.canvas = document.createElement('canvas');
    this.canvas.style.height = (height || 260) + 'px';
    parent.appendChild(this.canvas);
    this.ctx = this.canvas.getContext('2d');
    this.model = { lines: [], markers: [], unit: '' };
    this.drag = null;
    this.bind();
  }

  Chart.prototype.bind = function () {
    var self = this;
    var canvas = this.canvas;
    canvas.addEventListener('mousedown', function (e) {
      var x = self.localX(e);
      self.drag = { startX: x, x: x, pan: e.shiftKey, view: self.hooks.view().slice() };
      e.preventDefault();
    });
    this.onWindowMove = function (e) {
      if (!self.drag) return;
      self.drag.x = self.localX(e);
      if (self.drag.pan) {
        var v = self.drag.view;
        var dh = (self.drag.startX - self.drag.x) / self.plotWidth() * (v[1] - v[0]);
        self.hooks.setView(self.clamp([v[0] + dh, v[1] + dh]));
      } else {
        self.draw();
      }
    };
    this.onWindowUp = function () {
      if (!self.drag) return;
      var d = self.drag;
      self.drag = null;
      if (!d.pan && Math.abs(d.x - d.startX) > 4) {
        var a = self.toHours(Math.min(d.x, d.startX));
        var b = self.toHours(Math.max(d.x, d.startX));
        self.hooks.setView([a, b]);
      } else {
        self.draw();
      }
    };
    window.addEventListener('mousemove', this.onWindowMove);
    window.addEventListener('mouseup', this.onWindowUp);
    canvas.addEventListener('mousemove', function (e) {
      var x = self.localX(e);
      if (x < PAD.left || x > PAD.left + self.plotWidth()) {
        self.hooks.setHover(null);
        BCV.Chart.hideTooltip();
        return;
      }
      self.hooks.setHover(self.toHours(x));
      self.showTooltip(e);
    });
    canvas.addEventListener('mouseleave', function () {
      self.hooks.setHover(null);
      BCV.Chart.hideTooltip();
    });
    canvas.addEventListener('wheel', function (e) {
      e.preventDefault();
      var v = self.hooks.view();
      var at = self.toHours(self.localX(e));
      var factor = e.deltaY > 0 ? 1.25 : 0.8;
      self.hooks.setView(self.clamp([at - (at - v[0]) * factor, at + (v[1] - at) * factor]));
    }, { passive: false });
    canvas.addEventListener('dblclick', function () {
      self.hooks.setView(self.hooks.full().slice());
    });
  };

  Chart.prototype.destroy = function () {
    if (this.onWindowMove) window.removeEventListener('mousemove', this.onWindowMove);
    if (this.onWindowUp) window.removeEventListener('mouseup', this.onWindowUp);
    this.onWindowMove = null;
    this.onWindowUp = null;
    this.drag = null;
  };

  /** Keeps a window inside the run and at least a minute wide. */
  Chart.prototype.clamp = function (view) {
    var full = this.hooks.full();
    var span = Math.max(view[1] - view[0], 1 / 60);
    span = Math.min(span, full[1] - full[0]);
    var a = Math.max(full[0], Math.min(view[0], full[1] - span));
    return [a, a + span];
  };

  Chart.prototype.localX = function (e) {
    return e.clientX - this.canvas.getBoundingClientRect().left;
  };

  Chart.prototype.plotWidth = function () {
    return Math.max(10, this.canvas.clientWidth - PAD.left - PAD.right);
  };

  Chart.prototype.plotHeight = function () {
    return Math.max(10, this.canvas.clientHeight - PAD.top - PAD.bottom);
  };

  Chart.prototype.toHours = function (x) {
    var v = this.hooks.view();
    return v[0] + (x - PAD.left) / this.plotWidth() * (v[1] - v[0]);
  };

  Chart.prototype.toX = function (hours) {
    var v = this.hooks.view();
    return PAD.left + (hours - v[0]) / (v[1] - v[0]) * this.plotWidth();
  };

  /** model: { lines: [{label, colour, xs, ys, dash, width}], markers: [{hours, colour, label}], unit } */
  Chart.prototype.render = function (model) {
    this.model = model;
    this.draw();
  };

  /**
   * The visible values' range. Overlays (caps, targets) stretch it only up to twice the main lines' top, so a
   * far-off limit such as a food ceiling cannot flatten the lines it belongs to.
   */
  Chart.prototype.yRange = function () {
    var v = this.hooks.view();
    function range(lines) {
      var min = Infinity;
      var max = -Infinity;
      lines.forEach(function (line) {
        var xs = line.xs;
        var ys = line.ys;
        for (var i = 0; i < xs.length; i++) {
          if (xs[i] < v[0] && i + 1 < xs.length && xs[i + 1] < v[0]) continue;
          if (xs[i] > v[1] && i > 0 && xs[i - 1] > v[1]) break;
          var y = ys[i];
          if (y === null || y === undefined || !isFinite(y)) continue;
          if (y < min) min = y;
          if (y > max) max = y;
        }
      });
      return [min, max];
    }
    var main = range(this.model.lines.filter(function (l) { return !l.overlay; }));
    var extra = range(this.model.lines.filter(function (l) { return l.overlay; }));
    var min = main[0];
    var max = main[1];
    if (min === Infinity) {
      min = extra[0];
      max = extra[1];
    } else if (extra[0] !== Infinity) {
      var room = Math.max(max * 2, max + 1);
      min = Math.min(min, extra[0]);
      max = Math.max(max, Math.min(extra[1], room));
    }
    if (min === Infinity) return [0, 1];
    if (min > 0) min = 0;
    if (max === min) max = min + 1;
    return [min, max + (max - min) * 0.06];
  };

  function niceStep(span, target) {
    var raw = span / target;
    var magnitude = Math.pow(10, Math.floor(Math.log10(raw)));
    var norm = raw / magnitude;
    var step = norm <= 1 ? 1 : norm <= 2 ? 2 : norm <= 2.5 ? 2.5 : norm <= 5 ? 5 : 10;
    return step * magnitude;
  }

  Chart.prototype.draw = function () {
    var canvas = this.canvas;
    var dpr = window.devicePixelRatio || 1;
    var w = canvas.clientWidth;
    var h = canvas.clientHeight;
    if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
      canvas.width = Math.round(w * dpr);
      canvas.height = Math.round(h * dpr);
    }
    var ctx = this.ctx;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, w, h);
    var view = this.hooks.view();
    var yr = this.yRange();
    this.yr = yr;
    var pw = this.plotWidth();
    var ph = this.plotHeight();
    var self = this;
    function toY(value) {
      return PAD.top + ph - (value - yr[0]) / (yr[1] - yr[0]) * ph;
    }

    // grid and axes
    ctx.font = '11px system-ui, sans-serif';
    ctx.fillStyle = '#9aa1ad';
    ctx.strokeStyle = '#262c39';
    ctx.lineWidth = 1;
    var step = niceStep(yr[1] - yr[0], Math.max(2, Math.floor(ph / 45)));
    ctx.textAlign = 'right';
    ctx.textBaseline = 'middle';
    for (var yv = Math.ceil(yr[0] / step) * step; yv <= yr[1] + 1e-9; yv += step) {
      var y = Math.round(toY(yv)) + 0.5;
      ctx.beginPath();
      ctx.moveTo(PAD.left, y);
      ctx.lineTo(PAD.left + pw, y);
      ctx.stroke();
      ctx.fillText(BCV.format.number(Math.abs(yv) < step / 1e6 ? 0 : yv, true), PAD.left - 6, y);
    }
    var span = view[1] - view[0];
    var xticks = BCV.time.ticks(view[0], view[1], Math.max(2, Math.floor(pw / 90)));
    ctx.textAlign = 'center';
    ctx.textBaseline = 'top';
    xticks.forEach(function (t) {
      var x = Math.round(self.toX(t)) + 0.5;
      ctx.beginPath();
      ctx.moveTo(x, PAD.top);
      ctx.lineTo(x, PAD.top + ph);
      ctx.stroke();
      ctx.fillText(BCV.time.label(t, span), x, PAD.top + ph + 5);
    });

    ctx.save();
    ctx.beginPath();
    ctx.rect(PAD.left, PAD.top, pw, ph);
    ctx.clip();

    // markers
    this.model.markers.forEach(function (marker) {
      if (marker.hours < view[0] || marker.hours > view[1]) return;
      var x = Math.round(self.toX(marker.hours)) + 0.5;
      ctx.strokeStyle = marker.colour;
      ctx.globalAlpha = 0.55;
      ctx.setLineDash([2, 3]);
      ctx.beginPath();
      ctx.moveTo(x, PAD.top);
      ctx.lineTo(x, PAD.top + ph);
      ctx.stroke();
    });
    ctx.globalAlpha = 1;
    ctx.setLineDash([]);

    // lines; when there are more points than pixels, each pixel column draws its min and max
    this.model.lines.forEach(function (line) {
      ctx.strokeStyle = line.colour;
      ctx.lineWidth = line.width || 1.6;
      ctx.setLineDash(line.dash || []);
      ctx.globalAlpha = line.alpha || 1;
      ctx.beginPath();
      var xs = line.xs;
      var ys = line.ys;
      var pen = false;
      var column = null;
      var colMin = 0;
      var colMax = 0;
      var lastY = 0;
      function flushColumn() {
        if (pen && column !== null && colMax - colMin > 0.5) {
          ctx.lineTo(column, colMin);
          ctx.lineTo(column, colMax);
          ctx.lineTo(column, lastY);
        }
      }
      for (var i = 0; i < xs.length; i++) {
        if (xs[i] < view[0] && i + 1 < xs.length && xs[i + 1] < view[0]) continue;
        var value = ys[i];
        if (value === null || value === undefined || !isFinite(value)) {
          flushColumn();
          pen = false;
          column = null;
          continue;
        }
        var x = self.toX(xs[i]);
        var y = toY(value);
        var col = Math.round(x);
        if (pen && col === column) {
          if (y < colMin) colMin = y;
          if (y > colMax) colMax = y;
          lastY = y;
          continue;
        }
        flushColumn();
        if (pen) ctx.lineTo(x, y);
        else ctx.moveTo(x, y);
        pen = true;
        column = col;
        colMin = colMax = lastY = y;
        if (xs[i] > view[1]) break;
      }
      flushColumn();
      ctx.stroke();
      // a point with no neighbour draws no segment: mark it
      ctx.fillStyle = line.colour;
      for (var j = 0; j < xs.length; j++) {
        if (ys[j] === null || ys[j] === undefined || xs[j] < view[0] || xs[j] > view[1]) continue;
        var before = j > 0 ? ys[j - 1] : null;
        var after = j + 1 < xs.length ? ys[j + 1] : null;
        if ((before === null || before === undefined) && (after === null || after === undefined)) {
          ctx.beginPath();
          ctx.arc(self.toX(xs[j]), toY(ys[j]), 2.5, 0, Math.PI * 2);
          ctx.fill();
        }
      }
    });
    ctx.globalAlpha = 1;
    ctx.setLineDash([]);

    // crosshair
    var hover = this.hooks.hover();
    if (hover !== null && hover >= view[0] && hover <= view[1]) {
      var hx = Math.round(this.toX(hover)) + 0.5;
      ctx.strokeStyle = 'rgba(255,213,106,0.7)';
      ctx.lineWidth = 1;
      ctx.beginPath();
      ctx.moveTo(hx, PAD.top);
      ctx.lineTo(hx, PAD.top + ph);
      ctx.stroke();
    }

    // drag selection
    if (this.drag && !this.drag.pan) {
      ctx.fillStyle = 'rgba(215,181,109,0.18)';
      var a = Math.min(this.drag.startX, this.drag.x);
      ctx.fillRect(a, PAD.top, Math.abs(this.drag.x - this.drag.startX), ph);
    }
    ctx.restore();
    ctx.strokeStyle = '#3c4558';
    ctx.strokeRect(PAD.left + 0.5, PAD.top + 0.5, pw, ph);
  };

  /** Every line's value at the hovered hour, highest first, plus the markers near it. */
  Chart.prototype.valuesAt = function (hours) {
    var rows = [];
    this.model.lines.forEach(function (line) {
      if (line.hideInTooltip) return;
      var i = BCV.time.indexAt(line.xs, hours);
      if (i < 0) return;
      var value = line.ys[i];
      if (value === null || value === undefined) return;
      rows.push({ label: line.label, colour: line.colour, value: value, dash: !!(line.dash && line.dash.length) });
    });
    rows.sort(function (a, b) { return b.value - a.value; });
    return rows;
  };

  Chart.prototype.showTooltip = function (e) {
    var hours = this.hooks.hover();
    if (hours === null) return;
    var view = this.hooks.view();
    var rows = this.valuesAt(hours);
    var near = (view[1] - view[0]) / this.plotWidth() * 4;
    var markers = this.model.markers.filter(function (m) { return Math.abs(m.hours - hours) <= near; });
    var unit = this.model.unit;
    var html = '<div class="time">' + BCV.time.label(hours, view[1] - view[0]) +
      ' <span class="muted">(' + BCV.format.number(hours) + ' h)</span></div>';
    rows.slice(0, 24).forEach(function (row) {
      html += '<div class="line"><span class="swatch" style="background:' + row.colour + '"></span>' +
        BCV.format.escape(row.label) + '<span class="value">' + BCV.format.withUnit(row.value, unit) + '</span></div>';
    });
    if (rows.length > 24) html += '<div class="muted">… ' + (rows.length - 24) + ' more</div>';
    markers.slice(0, 6).forEach(function (m) {
      html += '<div class="marker">▏' + BCV.format.escape(m.label) + '</div>';
    });
    var tip = document.getElementById('tooltip');
    tip.innerHTML = html;
    tip.hidden = false;
    var x = e.clientX + 16;
    var y = e.clientY + 12;
    if (x + tip.offsetWidth > window.innerWidth - 8) x = e.clientX - tip.offsetWidth - 16;
    if (y + tip.offsetHeight > window.innerHeight - 8) y = Math.max(8, window.innerHeight - tip.offsetHeight - 8);
    tip.style.left = x + 'px';
    tip.style.top = y + 'px';
  };

  Chart.hideTooltip = function () {
    var tip = document.getElementById('tooltip');
    if (tip) tip.hidden = true;
  };

  return Chart;
})();
