/* MemoSim Story runtime — GPL-2.0-or-later, part of MemoSim (a NetLogo fork).
 *
 * Injected into every Story tab page before the story itself. It gives authored HTML three things:
 *   1. a promise-based bridge to the running model  (window.MemoStory.call / run / report / observe)
 *   2. declarative live widgets, so a story only needs a div:
 *        <div data-ms-chart='{"title":"…","series":[…],"ticks":200,"params":["rate"]}'></div>
 *        <div data-ms-scenarios='{"scenarios":[{"label":"…","params":{…}}],…}'></div>
 *        <div data-ms-monitor='{"code":"count turtles","label":"Population"}'></div>
 *   3. the visual language of the tab (typography, cards, buttons) via injected CSS.
 *
 * Everything degrades to a readable message when the page is opened outside MemoSim.
 */
(function () {
  "use strict";

  var PALETTE = ["#3b82f6", "#ef4444", "#10b981", "#f59e0b", "#8b5cf6", "#ec4899", "#14b8a6", "#f97316",
                 "#6366f1", "#84cc16"];

  /* ---------------------------------------------------------------- bridge */

  var pending = Object.create(null);
  var seq = 0;
  var transportUp = !!(window.nlStory && window.nlStory.call);

  window.__memosimDeliver = function (id, json) {
    var entry = pending[id];
    if (!entry) return;
    delete pending[id];
    var parsed;
    try { parsed = JSON.parse(json); } catch (e) { parsed = { ok: false, error: "unreadable reply" }; }
    entry.resolve(parsed);
  };

  function call(method, args) {
    if (!transportUp) return Promise.resolve({ ok: false, error: "no-model", message: "No model connection." });
    return new Promise(function (resolve) {
      var id = "s" + (++seq);
      pending[id] = { resolve: resolve };
      try { window.nlStory.call(id, method, JSON.stringify(args || {})); }
      catch (e) { delete pending[id]; resolve({ ok: false, error: String(e) }); }
    });
  }

  var api = {
    call: call,
    /** model metadata: title, tick, params, plots, experiments, theme */
    info: function () { return call("info", {}); },
    /** run NetLogo commands, e.g. "setup" or "set n-people 300" */
    run: function (code) { return call("command", { code: code }); },
    /** evaluate one reporter and get its value */
    report: function (code) { return call("report", { code: code }); },
    /** run the model for N ticks and sample reporters per tick */
    observe: function (o) { return call("observe", o || {}); },
    /** stop a long run */
    stop: function () { return call("stop", {}); },
    /** format a number the way the tab does (1 234, 3 decimals max) */
    num: function (v) {
      if (v === null || v === undefined) return "—";
      if (typeof v !== "number") return String(v);
      if (!isFinite(v)) return String(v);
      var a = Math.abs(v);
      if (a >= 1000) return v.toLocaleString(undefined, { maximumFractionDigits: 0 });
      if (a >= 1) return v.toLocaleString(undefined, { maximumFractionDigits: 2 });
      return v.toPrecision(3);
    },
    palette: PALETTE.slice()
  };
  window.MemoStory = api;

  /* ------------------------------------------------------------------ theme */

  var THEME_CSS = [
    ":root{--ms-bg:#ffffff;--ms-fg:#16181d;--ms-muted:#6b7280;--ms-border:#e3e6ea;--ms-card:#f8f9fb;",
    "--ms-accent:#2563eb;--ms-warn:#b45309;--ms-ok:#059669;}",
    'html[data-ms-theme="dark"]{--ms-bg:#15171c;--ms-fg:#e8eaed;--ms-muted:#9aa1ab;--ms-border:#2c313a;',
    "--ms-card:#1c1f26;--ms-accent:#6aa6f5;--ms-warn:#f0b46b;--ms-ok:#4ade80;}",
    "html,body{background:var(--ms-bg);color:var(--ms-fg);}",
    "body{margin:0;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Inter,sans-serif;",
    "font-size:16px;line-height:1.62;-webkit-font-smoothing:antialiased;}",
    ".ms-story{max-width:820px;margin:0 auto;padding:36px 40px 96px;}",
    ".ms-story h1{font-size:34px;line-height:1.2;letter-spacing:-.02em;margin:8px 0 6px;font-weight:650;}",
    ".ms-story h2{font-size:23px;line-height:1.3;letter-spacing:-.01em;margin:44px 0 10px;font-weight:620;}",
    ".ms-story h3{font-size:18px;margin:28px 0 8px;font-weight:600;}",
    ".ms-story p{margin:12px 0;color:var(--ms-fg);}",
    ".ms-story p.ms-lede{font-size:19px;color:var(--ms-muted);margin-bottom:22px;}",
    ".ms-story hr{border:none;border-top:1px solid var(--ms-border);margin:36px 0;}",
    ".ms-story blockquote{margin:20px 0;padding:2px 18px;border-left:3px solid var(--ms-accent);color:var(--ms-muted);}",
    ".ms-story ul,.ms-story ol{padding-left:22px;}.ms-story li{margin:6px 0;}",
    ".ms-story a{color:var(--ms-accent);}",
    ".ms-story code{background:var(--ms-card);border:1px solid var(--ms-border);border-radius:4px;",
    "padding:1px 5px;font-size:.88em;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;}",
    ".ms-story pre{background:var(--ms-card);border:1px solid var(--ms-border);border-radius:10px;padding:14px;overflow:auto;}",
    ".ms-story pre code{border:none;background:none;padding:0;}",
    ".ms-story table{border-collapse:collapse;width:100%;margin:18px 0;font-size:15px;}",
    ".ms-story th,.ms-story td{border-bottom:1px solid var(--ms-border);padding:8px 10px;text-align:left;}",
    ".ms-story th{font-weight:600;color:var(--ms-muted);font-size:13px;text-transform:uppercase;letter-spacing:.04em;}",
    ".ms-card{border:1px solid var(--ms-border);background:var(--ms-card);border-radius:14px;",
    "padding:16px 18px;margin:22px 0;}",
    ".ms-card-head{display:flex;align-items:baseline;justify-content:space-between;gap:12px;margin-bottom:4px;}",
    ".ms-card-title{font-weight:620;font-size:16px;}",
    ".ms-card-sub{color:var(--ms-muted);font-size:13px;}",
    ".ms-plot{width:100%;display:block;margin-top:8px;}",
    ".ms-legend{display:flex;flex-wrap:wrap;gap:6px 16px;margin:10px 0 0;font-size:13px;color:var(--ms-muted);}",
    ".ms-legend button{display:inline-flex;align-items:center;gap:7px;background:none;border:none;color:inherit;",
    "font:inherit;cursor:pointer;padding:2px 0;}",
    ".ms-legend button[aria-pressed=false]{opacity:.4;}",
    ".ms-swatch{width:10px;height:10px;border-radius:3px;display:inline-block;}",
    ".ms-controls{display:grid;grid-template-columns:repeat(auto-fit,minmax(190px,1fr));gap:12px 20px;margin:14px 0 4px;}",
    ".ms-control{display:flex;flex-direction:column;gap:4px;font-size:13px;color:var(--ms-muted);}",
    ".ms-control-row{display:flex;align-items:center;justify-content:space-between;gap:8px;}",
    ".ms-control strong{color:var(--ms-fg);font-weight:600;font-variant-numeric:tabular-nums;}",
    ".ms-control input[type=range]{width:100%;accent-color:var(--ms-accent);}",
    ".ms-control select{background:var(--ms-bg);color:var(--ms-fg);border:1px solid var(--ms-border);",
    "border-radius:7px;padding:5px 7px;font:inherit;}",
    ".ms-control input[type=checkbox]{accent-color:var(--ms-accent);width:16px;height:16px;}",
    ".ms-actions{display:flex;align-items:center;gap:10px;margin-top:12px;flex-wrap:wrap;}",
    ".ms-btn{background:var(--ms-accent);color:#fff;border:none;border-radius:8px;padding:7px 14px;",
    "font:inherit;font-size:14px;font-weight:560;cursor:pointer;}",
    ".ms-btn.secondary{background:transparent;color:var(--ms-fg);border:1px solid var(--ms-border);}",
    ".ms-btn:disabled{opacity:.55;cursor:default;}",
    ".ms-status{margin-left:auto;color:var(--ms-muted);font-size:12.5px;font-variant-numeric:tabular-nums;}",
    ".ms-status.error{color:var(--ms-warn);}",
    ".ms-kpis{display:grid;grid-template-columns:repeat(auto-fit,minmax(140px,1fr));gap:12px;margin:22px 0;}",
    ".ms-kpi{border:1px solid var(--ms-border);border-radius:12px;padding:12px 14px;background:var(--ms-card);}",
    ".ms-kpi-label{font-size:12px;color:var(--ms-muted);text-transform:uppercase;letter-spacing:.05em;}",
    ".ms-kpi-value{font-size:25px;font-weight:640;letter-spacing:-.02em;font-variant-numeric:tabular-nums;}",
    ".ms-kpi-note{font-size:12px;color:var(--ms-muted);}",
    ".ms-tip{position:fixed;pointer-events:none;z-index:9999;background:var(--ms-fg);color:var(--ms-bg);",
    "font-size:12px;padding:5px 8px;border-radius:6px;opacity:0;transition:opacity .1s;white-space:nowrap;}",
    ".ms-note{font-size:12.5px;color:var(--ms-muted);margin-top:6px;}",
    "@media (max-width:640px){.ms-story{padding:24px 18px 64px;}.ms-story h1{font-size:27px;}}",
    "@media print{html,body{background:#fff;color:#000;}.ms-actions,.ms-controls{display:none;}}"
  ].join("");

  function injectTheme() {
    var style = document.createElement("style");
    style.id = "ms-base-style";
    style.textContent = THEME_CSS;
    document.head.appendChild(style);
  }

  /* ------------------------------------------------------------- chart core */

  function niceTicks(min, max, count) {
    if (!isFinite(min) || !isFinite(max)) return { min: 0, max: 1, ticks: [0, 1] };
    if (min === max) { var pad = Math.abs(min) * 0.1 || 1; min -= pad; max += pad; }
    var span = max - min;
    var step = Math.pow(10, Math.floor(Math.log(span / count) / Math.LN10));
    var err = (span / count) / step;
    if (err >= 7.5) step *= 10; else if (err >= 3.5) step *= 5; else if (err >= 1.5) step *= 2;
    var start = Math.floor(min / step) * step;
    var end = Math.ceil(max / step) * step;
    var ticks = [];
    for (var v = start; v <= end + step * 1e-6; v += step) ticks.push(Math.round(v / step) * step);
    return { min: start, max: end, ticks: ticks, step: step };
  }

  function fmtAxis(v) {
    if (v === 0) return "0";
    var a = Math.abs(v);
    if (a >= 1e6) return (v / 1e6).toFixed(a >= 1e7 ? 0 : 1).replace(/\.0$/, "") + "M";
    if (a >= 1e3) return (v / 1e3).toFixed(a >= 1e4 ? 0 : 1).replace(/\.0$/, "") + "k";
    if (a >= 1) return String(Math.round(v * 100) / 100);
    return String(Number(v.toPrecision(2)));
  }

  function cssVar(name, fallback) {
    var v = getComputedStyle(document.documentElement).getPropertyValue(name);
    return (v && v.trim()) || fallback;
  }

  function Chart(canvas) {
    this.canvas = canvas;
    this.ctx = canvas.getContext("2d");
    this.series = [];
    this.hidden = {};
    this.hover = null;
    var self = this;
    canvas.addEventListener("mousemove", function (e) { self.hover = e; self.draw(); });
    canvas.addEventListener("mouseleave", function () { self.hover = null; self.draw(); });
    window.addEventListener("resize", function () { self.draw(); });
  }

  Chart.prototype.setData = function (x, series) {
    this.x = x;
    this.series = series;
    this.draw();
  };

  Chart.prototype.draw = function () {
    var canvas = this.canvas, ctx = this.ctx;
    var dpr = window.devicePixelRatio || 1;
    var cssW = canvas.clientWidth || 640;
    var cssH = canvas.clientHeight || 260;
    if (canvas.width !== Math.round(cssW * dpr) || canvas.height !== Math.round(cssH * dpr)) {
      canvas.width = Math.round(cssW * dpr);
      canvas.height = Math.round(cssH * dpr);
    }
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, cssW, cssH);

    var fg = cssVar("--ms-fg", "#111"), muted = cssVar("--ms-muted", "#888"), border = cssVar("--ms-border", "#ddd");
    var padL = 46, padR = 12, padT = 10, padB = 26;
    var plotW = Math.max(10, cssW - padL - padR), plotH = Math.max(10, cssH - padT - padB);

    var visible = this.series.filter(function (s) { return !this.hidden[s.key]; }, this);
    var lo = Infinity, hi = -Infinity;
    visible.forEach(function (s) {
      s.values.forEach(function (v) {
        if (typeof v === "number" && isFinite(v)) { if (v < lo) lo = v; if (v > hi) hi = v; }
      });
    });
    if (!isFinite(lo)) { lo = 0; hi = 1; }
    var scale = niceTicks(lo, hi, 4);
    var xs = this.x || [];
    var xMin = xs.length ? xs[0] : 0, xMax = xs.length ? xs[xs.length - 1] : 1;
    if (xMax === xMin) xMax = xMin + 1;

    function px(i) { return padL + (xs.length <= 1 ? 0 : plotW * (i / Math.max(1, xs.length - 1))); }
    function py(v) { return padT + plotH - plotH * ((v - scale.min) / (scale.max - scale.min || 1)); }

    ctx.font = "11px -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif";
    ctx.textBaseline = "middle";
    scale.ticks.forEach(function (t) {
      var y = py(t);
      if (y < padT - 1 || y > padT + plotH + 1) return;
      ctx.strokeStyle = border; ctx.globalAlpha = 0.7; ctx.lineWidth = 1;
      ctx.beginPath(); ctx.moveTo(padL, y); ctx.lineTo(padL + plotW, y); ctx.stroke();
      ctx.globalAlpha = 1; ctx.fillStyle = muted; ctx.textAlign = "right";
      ctx.fillText(fmtAxis(t), padL - 8, y);
    });

    var xTickCount = Math.min(6, Math.max(2, Math.round(plotW / 110)));
    for (var i = 0; i <= xTickCount; i++) {
      var frac = i / xTickCount;
      var idx = Math.round(frac * Math.max(0, xs.length - 1));
      var x = padL + plotW * frac;
      ctx.fillStyle = muted; ctx.textAlign = "center";
      ctx.fillText(fmtAxis(xs.length ? xs[idx] : frac), x, padT + plotH + 14);
    }

    ctx.strokeStyle = border; ctx.lineWidth = 1;
    ctx.beginPath(); ctx.moveTo(padL, padT); ctx.lineTo(padL, padT + plotH); ctx.lineTo(padL + plotW, padT + plotH); ctx.stroke();

    this.series.forEach(function (s, si) {
      if (this.hidden[s.key]) return;
      var color = s.color || PALETTE[si % PALETTE.length];
      ctx.strokeStyle = color; ctx.lineWidth = 2; ctx.lineJoin = "round";
      ctx.beginPath();
      var started = false;
      s.values.forEach(function (v, i) {
        if (typeof v !== "number" || !isFinite(v)) { started = false; return; }
        var X = px(i), Y = py(v);
        if (!started) { ctx.moveTo(X, Y); started = true; } else ctx.lineTo(X, Y);
      });
      ctx.stroke();
      if (s.values.length <= 40) {
        s.values.forEach(function (v, i) {
          if (typeof v !== "number" || !isFinite(v)) return;
          ctx.fillStyle = color; ctx.beginPath(); ctx.arc(px(i), py(v), 2.4, 0, Math.PI * 2); ctx.fill();
        });
      }
    }, this);

    if (this.hover) {
      var rect = canvas.getBoundingClientRect();
      var hx = this.hover.clientX - rect.left;
      if (hx >= padL && hx <= padL + plotW && xs.length > 1) {
        var t = (hx - padL) / plotW;
        var closest = Math.round(t * (xs.length - 1));
        var cx = px(closest);
        ctx.strokeStyle = muted; ctx.globalAlpha = 0.45; ctx.setLineDash([3, 3]);
        ctx.beginPath(); ctx.moveTo(cx, padT); ctx.lineTo(cx, padT + plotH); ctx.stroke();
        ctx.setLineDash([]); ctx.globalAlpha = 1;
        this.series.forEach(function (s, si) {
          if (this.hidden[s.key]) return;
          var v = s.values[closest];
          if (typeof v !== "number" || !isFinite(v)) return;
          ctx.fillStyle = s.color || PALETTE[si % PALETTE.length];
          ctx.beginPath(); ctx.arc(cx, py(v), 3.5, 0, Math.PI * 2); ctx.fill();
        }, this);
        showTip(this.canvas, this.hover, xs[closest], this.series.filter(function (s) { return !this.hidden[s.key]; }, this), closest);
      } else hideTip();
    }
  };

  var tipEl = null;
  function showTip(canvas, evt, xValue, series, i) {
    if (!tipEl) { tipEl = document.createElement("div"); tipEl.className = "ms-tip"; document.body.appendChild(tipEl); }
    var rows = series.map(function (s) {
      var v = s.values[i];
      return "<span style='display:inline-block;width:8px;height:8px;border-radius:2px;margin-right:6px;background:" +
        (s.color || "#888") + "'></span>" + s.key + " <b>" + api.num(v) + "</b>";
    });
    tipEl.innerHTML = "<div style='opacity:.75;margin-bottom:3px'>tick " + fmtAxis(xValue) + "</div>" + rows.join("<br>");
    tipEl.style.opacity = "1";
    var br = canvas.getBoundingClientRect();
    tipEl.style.left = Math.min(window.innerWidth - tipEl.offsetWidth - 8, evt.clientX + 14) + "px";
    tipEl.style.top = Math.max(8, evt.clientY - tipEl.offsetHeight - 12) + "px";
  }
  function hideTip() { if (tipEl) tipEl.style.opacity = "0"; }

  function BarChart(canvas) {
    this.canvas = canvas;
    this.ctx = canvas.getContext("2d");
    this.groups = [];
    this.names = [];
    this.hover = null;
    var self = this;
    canvas.addEventListener("mousemove", function (e) { self.hover = e; self.draw(); });
    canvas.addEventListener("mouseleave", function () { self.hover = null; self.draw(); });
    window.addEventListener("resize", function () { self.draw(); });
  }

  BarChart.prototype.setData = function (groups, names) { this.groups = groups; this.names = names; this.draw(); };

  BarChart.prototype.draw = function () {
    var canvas = this.canvas, ctx = this.ctx;
    var dpr = window.devicePixelRatio || 1;
    var cssW = canvas.clientWidth || 640, cssH = canvas.clientHeight || 260;
    if (canvas.width !== Math.round(cssW * dpr) || canvas.height !== Math.round(cssH * dpr)) {
      canvas.width = Math.round(cssW * dpr); canvas.height = Math.round(cssH * dpr);
    }
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, cssW, cssH);
    var muted = cssVar("--ms-muted", "#888"), border = cssVar("--ms-border", "#ddd");
    var padL = 48, padR = 12, padT = 12, padB = 44;
    var plotW = Math.max(10, cssW - padL - padR), plotH = Math.max(10, cssH - padT - padB);
    var hi = 0;
    this.groups.forEach(function (g) { g.values.forEach(function (v) { if (v > hi) hi = v; }); });
    var scale = niceTicks(0, hi || 1, 4);
    var py = function (v) { return padT + plotH - plotH * (v / (scale.max || 1)); };

    ctx.font = "11px -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif";
    ctx.textBaseline = "middle";
    scale.ticks.forEach(function (t) {
      var y = py(t);
      ctx.strokeStyle = border; ctx.globalAlpha = 0.7;
      ctx.beginPath(); ctx.moveTo(padL, y); ctx.lineTo(padL + plotW, y); ctx.stroke();
      ctx.globalAlpha = 1; ctx.fillStyle = muted; ctx.textAlign = "right";
      ctx.fillText(fmtAxis(t), padL - 8, y);
    });

    var groupW = plotW / Math.max(1, this.groups.length);
    var barW = Math.min(46, (groupW - 16) / Math.max(1, this.names.length));
    var hovered = null;
    if (this.hover) {
      var rect = canvas.getBoundingClientRect();
      var mx = this.hover.clientX - rect.left;
      hovered = Math.floor((mx - padL) / groupW);
    }
    this.groups.forEach(function (g, gi) {
      var gx = padL + groupW * gi;
      g.values.forEach(function (v, vi) {
        var x = gx + groupW / 2 - (barW * g.names.length) / 2 + barW * vi + 3;
        var y = py(v), h = Math.max(1, padT + plotH - y);
        ctx.fillStyle = g.colors[vi] || PALETTE[vi % PALETTE.length];
        ctx.globalAlpha = hovered === null || hovered === gi ? 1 : 0.45;
        var r = Math.min(4, barW / 2);
        ctx.beginPath();
        ctx.moveTo(x, y + h); ctx.lineTo(x, y + r);
        ctx.quadraticCurveTo(x, y, x + r, y);
        ctx.lineTo(x + barW - 6 - r, y);
        ctx.quadraticCurveTo(x + barW - 6, y, x + barW - 6, y + r);
        ctx.lineTo(x + barW - 6, y + h);
        ctx.closePath(); ctx.fill();
        ctx.globalAlpha = 1;
        ctx.fillStyle = cssVar("--ms-fg", "#111"); ctx.textAlign = "center"; ctx.textBaseline = "bottom";
        if (barW > 26) ctx.fillText(fmtAxis(v), x + (barW - 6) / 2, y - 4);
        ctx.textBaseline = "middle";
      });
      ctx.fillStyle = muted; ctx.textAlign = "center";
      var label = g.label.length > 18 && groupW < 120 ? g.label.slice(0, 16) + "…" : g.label;
      ctx.fillText(label, gx + groupW / 2, padT + plotH + 16);
    });
    ctx.strokeStyle = border;
    ctx.beginPath(); ctx.moveTo(padL, padT + plotH); ctx.lineTo(padL + plotW, padT + plotH); ctx.stroke();
  };

  /* --------------------------------------------------------------- widgets */

  function el(tag, cls, text) {
    var e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text !== undefined) e.textContent = text;
    return e;
  }

  function parseSpec(node, attr, fallbackAttr) {
    var raw = node.getAttribute(attr);
    if (!raw) return null;
    try { return JSON.parse(raw); }
    catch (e) {
      node.innerHTML = "<div class='ms-card-sub' style='color:var(--ms-warn)'>Story widget has invalid JSON in " +
        attr + ": " + String(e.message) + "</div>";
      return null;
    }
  }

  function statusLine(node) {
    var s = el("div", "ms-status");
    node.appendChild(s);
    return s;
  }

  function setStatus(target, text, isError) {
    target.textContent = text || "";
    target.className = "ms-status" + (isError ? " error" : "");
  }

  /** slider / switch / chooser control for one model parameter */
  function controlFor(param, onChange) {
    var wrap = el("label", "ms-control");
    var row = el("div", "ms-control-row");
    var name = el("span", null, param.display || param.key);
    var value = el("strong", null, param.kind === "switch" ? (param.value ? "on" : "off") : api.num(param.value));
    row.appendChild(name); row.appendChild(value);
    wrap.appendChild(row);

    if (param.kind === "slider") {
      var input = document.createElement("input");
      input.type = "range";
      input.min = String(param.min);
      input.max = String(param.max);
      input.step = String(param.step || 1);
      input.value = String(param.value);
      input.addEventListener("input", function () {
        value.textContent = api.num(Number(input.value));
        onChange(Number(input.value));
      });
      wrap.appendChild(input);
    } else if (param.kind === "switch") {
      var cb = document.createElement("input");
      cb.type = "checkbox"; cb.checked = !!param.value;
      cb.addEventListener("change", function () {
        value.textContent = cb.checked ? "on" : "off";
        onChange(cb.checked);
      });
      row.insertBefore(cb, row.firstChild);
      row.style.justifyContent = "flex-start";
    } else if (param.kind === "chooser") {
      var sel = document.createElement("select");
      (param.choices || []).forEach(function (c) {
        var o = document.createElement("option");
        o.value = String(c); o.textContent = String(c);
        if (String(c) === String(param.value)) o.selected = true;
        sel.appendChild(o);
      });
      sel.addEventListener("change", function () {
        value.textContent = sel.value;
        onChange(sel.value);
      });
      wrap.appendChild(sel);
    } else {
      var text = document.createElement("input");
      text.type = "text"; text.value = String(param.value == null ? "" : param.value);
      text.style.cssText = "background:var(--ms-bg);color:var(--ms-fg);border:1px solid var(--ms-border);border-radius:7px;padding:5px 7px;font:inherit;";
      text.addEventListener("change", function () { onChange(text.value); });
      wrap.appendChild(text);
    }
    return wrap;
  }

  function buildChart(node) {
    var spec = parseSpec(node, "data-ms-chart");
    if (!spec) return;
    node.className = "ms-card";
    node.innerHTML = "";
    var head = el("div", "ms-card-head");
    head.appendChild(el("div", "ms-card-title", spec.title || "Model dynamics"));
    var sub = el("div", "ms-card-sub", (spec.ticks || 200) + " ticks");
    head.appendChild(sub);
    node.appendChild(head);

    var canvas = document.createElement("canvas");
    canvas.className = "ms-plot";
    canvas.style.height = (spec.height || 260) + "px";
    node.appendChild(canvas);
    var chart = new Chart(canvas);

    var legend = el("div", "ms-legend");
    node.appendChild(legend);

    var controls = el("div", "ms-controls");
    node.appendChild(controls);

    var actions = el("div", "ms-actions");
    var runBtn = el("button", "ms-btn", spec.runLabel || "Run");
    var resetBtn = el("button", "ms-btn secondary", "Reset parameters");
    actions.appendChild(runBtn); actions.appendChild(resetBtn);
    var status = statusLine(actionStatusHolder(actions));
    node.appendChild(actions);

    var params = {};
    var series = (spec.series || []).map(function (s, i) {
      return { key: s.key || ("Series " + (i + 1)), code: s.code || s.reporter, color: s.color || PALETTE[i % PALETTE.length] };
    });

    function renderLegend(dummy) {
      legend.innerHTML = "";
      series.forEach(function (s) {
        var b = el("button");
        b.setAttribute("aria-pressed", chart.hidden[s.key] ? "false" : "true");
        var sw = el("span", "ms-swatch");
        sw.style.background = s.color;
        b.appendChild(sw); b.appendChild(document.createTextNode(s.key));
        b.addEventListener("click", function () {
          chart.hidden[s.key] = !chart.hidden[s.key];
          renderLegend();
          chart.draw();
        });
        legend.appendChild(b);
      });
    }
    renderLegend();

    var busy = false;
    function run() {
      if (busy) return;
      busy = true; runBtn.disabled = true; resetBtn.disabled = true;
      setStatus(status, "running…");
      var t0 = performance.now();
      api.observe({
        setup: spec.setup === undefined ? "setup" : spec.setup,
        go: spec.go || "go",
        ticks: spec.ticks || 200,
        params: params,
        series: series.map(function (s) { return { key: s.key, code: s.code }; })
      }).then(function (r) {
        busy = false; runBtn.disabled = false; resetBtn.disabled = false;
        if (!r.ok) {
          setStatus(status, (r.errors && r.errors[0] && r.errors[0].message) || r.message || "run failed", true);
          return;
        }
        var xs = r.ticks || [];
        var data = series.map(function (s) {
          var vals = (r.series && r.series[s.key]) || [];
          return { key: s.key, color: s.color, values: vals };
        });
        chart.setData(xs, data);
        var ms = Math.round(performance.now() - t0);
        setStatus(status, xs.length + " ticks · " + ms + " ms" + (r.warning ? " · " + r.warning : ""));
      });
    }

    runBtn.addEventListener("click", run);
    resetBtn.addEventListener("click", function () {
      params = {};
      api.info().then(function (info) {
        if (!info.ok) return;
        controls.innerHTML = "";
        (info.params || []).forEach(function (p) {
          if (!(spec.params || []).length || spec.params.indexOf(p.key) >= 0) {
            controls.appendChild(controlFor(p, function (v) { params[p.key] = v; }));
          }
        });
      });
    });

    api.info().then(function (info) {
      if (!info.ok) {
        setStatus(status, (info.errors && info.errors[0] && info.errors[0].message) || "model not available", true);
        return;
      }
      applyTheme(info.theme);
      var wanted = spec.params || [];
      var list = (info.params || []).filter(function (p) {
        return wanted.length === 0 ? false : wanted.indexOf(p.key) >= 0;
      });
      list.forEach(function (p) {
        controls.appendChild(controlFor(p, function (v) { params[p.key] = v; }));
      });
      if (!list.length) controls.style.display = "none";
      if (spec.runAtLoad) run();
      else setStatus(status, "press Run to simulate");
    });
  }

  function actionStatusHolder(actions) {
    var holder = el("div");
    holder.style.cssText = "margin-left:auto;display:flex;align-items:center;";
    actions.appendChild(holder);
    return holder;
  }

  function applyTheme(theme) {
    if (theme) document.documentElement.setAttribute("data-ms-theme", theme);
  }

  function buildScenarios(node) {
    var spec = parseSpec(node, "data-ms-scenarios");
    if (!spec) return;
    node.className = "ms-card";
    node.innerHTML = "";
    var head = el("div", "ms-card-head");
    head.appendChild(el("div", "ms-card-title", spec.title || "Scenario comparison"));
    head.appendChild(el("div", "ms-card-sub", (spec.metric || "final") + " value after " + (spec.ticks || 200) + " ticks"));
    node.appendChild(head);

    var canvas = document.createElement("canvas");
    canvas.className = "ms-plot";
    canvas.style.height = (spec.height || 250) + "px";
    node.appendChild(canvas);
    var bar = new BarChart(canvas);
    var legend = el("div", "ms-legend");
    node.appendChild(legend);
    var actions = el("div", "ms-actions");
    var runBtn = el("button", "ms-btn", spec.runLabel || "Compare scenarios");
    actions.appendChild(runBtn);
    var status = statusLine(actionStatusHolder(actions));
    node.appendChild(actions);

    var reporters = spec.series || [{ key: spec.title || "value", code: spec.reporter }];
    reporters.forEach(function (r, i) {
      var b = el("button");
      var sw = el("span", "ms-swatch"); sw.style.background = r.color || PALETTE[i % PALETTE.length];
      b.appendChild(sw); b.appendChild(document.createTextNode(r.key));
      legend.appendChild(b);
    });

    var busy = false;
    runBtn.addEventListener("click", function () {
      if (busy) return;
      busy = true; runBtn.disabled = true;
      var scenarios = spec.scenarios || [];
      setStatus(status, "running " + scenarios.length + " scenarios…");
      var groups = [];
      var chain = Promise.resolve();
      scenarios.forEach(function (sc, si) {
        chain = chain.then(function () {
          return api.observe({
            setup: spec.setup === undefined ? "setup" : spec.setup,
            go: spec.go || "go",
            ticks: spec.ticks || 200,
            params: sc.params || {},
            series: reporters.map(function (r) { return { key: r.key, code: r.code }; })
          }).then(function (r) {
            if (!r.ok) {
              setStatus(status, (sc.label || ("scenario " + (si + 1))) + ": " +
                ((r.errors && r.errors[0] && r.errors[0].message) || "failed"), true);
              return;
            }
            var values = reporters.map(function (rp) {
              var arr = (r.series && r.series[rp.key]) || [];
              var nums = arr.filter(function (v) { return typeof v === "number" && isFinite(v); });
              if (!nums.length) return 0;
              if ((spec.metric || "final") === "peak") return Math.max.apply(null, nums);
              if (spec.metric === "mean") return nums.reduce(function (a, b) { return a + b; }, 0) / nums.length;
              return nums[nums.length - 1];
            });
            groups.push({ label: sc.label || ("Scenario " + (si + 1)), values: values,
                          names: reporters.map(function (rp) { return rp.key; }),
                          colors: reporters.map(function (rp, i) { return rp.color || PALETTE[i % PALETTE.length]; }) });
          });
        });
      });
      chain.then(function () {
        busy = false; runBtn.disabled = false;
        bar.setData(groups, reporters.map(function (r) { return r.key; }));
        setStatus(status, groups.length + " scenarios compared");
      });
    });

    api.info().then(function (info) { if (info.ok) applyTheme(info.theme); });
  }

  function buildMonitor(node) {
    var spec = parseSpec(node, "data-ms-monitor");
    if (!spec) return;
    node.className = "ms-kpi";
    node.innerHTML = "";
    node.appendChild(el("div", "ms-kpi-label", spec.label || "value"));
    var val = el("div", "ms-kpi-value", "—");
    node.appendChild(val);
    if (spec.note) node.appendChild(el("div", "ms-kpi-note", spec.note));
    function refresh() {
      api.report(spec.code).then(function (r) {
        val.textContent = r.ok ? api.num(r.value) : "—";
        if (!r.ok) val.title = (r.errors && r.errors[0] && r.errors[0].message) || "error";
        else val.title = "";
      });
    }
    node.style.cursor = "pointer";
    node.title = "Click to refresh";
    node.addEventListener("click", refresh);
    refresh();
  }

  /* ------------------------------------------------------------------ boot */

  function boot() {
    injectTheme();
    api.info().then(function (info) {
      if (info && info.ok) applyTheme(info.theme);
    });
    var nodes = document.querySelectorAll("[data-ms-chart],[data-ms-scenarios],[data-ms-monitor]");
    for (var i = 0; i < nodes.length; i++) {
      var n = nodes[i];
      if (n.hasAttribute("data-ms-chart")) buildChart(n);
      else if (n.hasAttribute("data-ms-scenarios")) buildScenarios(n);
      else if (n.hasAttribute("data-ms-monitor")) buildMonitor(n);
    }
    document.documentElement.setAttribute("data-ms-ready", "1");
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", boot);
  else boot();
})();
