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


  /* ---------------------------------------------------------------- wording
   * The story is written by the author, but the runtime draws the buttons, statuses and captions.
   * They follow the page's language so a Persian story does not end with English chrome.
   */
  var STRINGS = {
    en: { run: "Run", reset: "Reset parameters", compare: "Compare scenarios", press: "press Run to simulate",
          running: "running…", failed: "run failed", ticksMs: "{n} ticks · {ms} ms",
          ticksOnly: "{n} ticks", compared: "{n} scenarios compared", afterTicks: "{metric} after {n} ticks",
          peak: "peak", final: "final", mean: "mean",
          notRun: "This chart was not run before the export, so it holds no data. Run it inside MemoSim to capture it.",
          kpiExport: "value at export", snapshot: "Static snapshot of a MemoSim story",
          snapshotNote: " · The curves are the runs made before the export; interactive charts run inside MemoSim." },
    fa: { run: "اجرا", reset: "بازنشانی پارامترها", compare: "مقایسهٔ سناریوها", press: "برای شبیه‌سازی «اجرا» را بزنید",
          running: "در حال اجرا…", failed: "اجرا ناموفق بود", ticksMs: "{n} تیک · {ms} میلی‌ثانیه",
          ticksOnly: "{n} تیک", compared: "{n} سناریو مقایسه شد", afterTicks: "{metric} پس از {n} تیک",
          peak: "مقدار اوج", final: "مقدار پایانی", mean: "میانگین",
          notRun: "این نمودار پیش از خروجی گرفتن اجرا نشد، پس داده‌ای ندارد. برای ثبت، آن را داخل MemoSim اجرا کنید.",
          kpiExport: "مقدار هنگام خروجی", snapshot: "تصویر ثابت از یک داستان MemoSim",
          snapshotNote: " · منحنی‌ها همان اجراهایی هستند که پیش از خروجی گرفتن انجام شد؛ نمودارهای تعاملی داخل MemoSim اجرا می‌شوند." },
    ar: { run: "تشغيل", reset: "إعادة تعيين المعلمات", compare: "مقارنة السيناريوهات", press: "اضغط تشغيل للمحاكاة",
          running: "جارٍ التشغيل…", failed: "فشل التشغيل", ticksMs: "{n} دورة · {ms} مللي ثانية",
          ticksOnly: "{n} دورة", compared: "تمت مقارنة {n} سيناريو", afterTicks: "{metric} بعد {n} دورة",
          peak: "قيمة الذروة", final: "القيمة النهائية", mean: "المتوسط",
          notRun: "لم يتم تشغيل هذا المخطط قبل التصدير، لذا لا يحتوي على بيانات. شغّله داخل MemoSim لتسجيله.",
          kpiExport: "القيمة عند التصدير", snapshot: "لقطة ثابتة من قصة MemoSim",
          snapshotNote: " · المنحنيات هي التشغيلات التي تمت قبل التصدير؛ المخططات التفاعلية تعمل داخل MemoSim." }
  };

  function lang() {
    var l = (document.documentElement.getAttribute("lang") || "en").toLowerCase();
    if (STRINGS[l]) return l;
    var two = l.slice(0, 2);
    return STRINGS[two] ? two : "en";
  }

  function tr(key, vars) {
    var table = STRINGS[lang()] || STRINGS.en;
    var text = table[key] !== undefined ? table[key] : STRINGS.en[key];
    if (vars) Object.keys(vars).forEach(function (k) { text = text.replace("{" + k + "}", vars[k]); });
    return text;
  }

  /* ---------------------------------------------------------------- bridge */

  var pending = Object.create(null);
  var seq = 0;

  /** The MemoSim side attaches `window.nlStory` after the page loads, so ask every time, never cache. */
  function bridgeUp() {
    // presence is enough: the Java side always exposes `call`, and `typeof` on an injected Java member is
    // not a reliable test across JavaFX versions
    return !!window.nlStory;
  }
  var transportUp = false; // kept only for the boot banner; refreshed by waitForBridge()

  window.__memosimDeliver = function (id, json) {
    var entry = pending[id];
    if (!entry) return;
    delete pending[id];
    var parsed;
    try { parsed = JSON.parse(json); } catch (e) { parsed = { ok: false, error: "unreadable reply" }; }
    entry.resolve(parsed);
  };

  function call(method, args) {
    if (!bridgeUp())
      return Promise.resolve({ ok: false, error: "no-model", message: "No model connection." });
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
    /* ---- palette ---------------------------------------------------------------------------------- */
    ":root{",
    "--ms-bg:#ffffff;--ms-panel:#ffffff;--ms-fg:#14181f;--ms-muted:#5f6b7a;--ms-border:#e4e8ef;",
    "--ms-card:#f7f9fc;--ms-ink-soft:#33404f;",
    "--ms-accent:#3b5bdb;--ms-accent-2:#0ca678;--ms-warm:#e8590c;--ms-violet:#7048e8;--ms-pink:#d6336c;",
    "--ms-accent-tint:rgba(59,91,219,.10);--ms-accent-line:rgba(59,91,219,.32);",
    "--ms-shadow:0 1px 2px rgba(16,24,40,.05),0 8px 24px -12px rgba(16,24,40,.18);",
    "--ms-hero:linear-gradient(135deg,rgba(59,91,219,.12),rgba(12,166,120,.10) 45%,rgba(112,72,232,.12));",
    "}",
    'html[data-ms-theme="dark"]{',
    "--ms-bg:#0f1216;--ms-panel:#161a20;--ms-fg:#e9edf3;--ms-muted:#9aa6b6;--ms-border:#262d38;",
    "--ms-card:#171c24;--ms-ink-soft:#c7d0dc;",
    "--ms-accent:#7c95f8;--ms-accent-2:#38d9a9;--ms-warm:#ffa94d;--ms-violet:#b197fc;--ms-pink:#f783ac;",
    "--ms-accent-tint:rgba(124,149,248,.14);--ms-accent-line:rgba(124,149,248,.38);",
    "--ms-shadow:0 1px 2px rgba(0,0,0,.4),0 14px 34px -18px rgba(0,0,0,.75);",
    "--ms-hero:linear-gradient(135deg,rgba(124,149,248,.16),rgba(56,217,169,.10) 45%,rgba(177,151,252,.16));",
    "}",
    /* ---- page ------------------------------------------------------------------------------------- */
    "html,body{background:var(--ms-bg);color:var(--ms-fg);}",
    "body{margin:0;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Inter,system-ui,sans-serif;",
    "font-size:16px;line-height:1.65;-webkit-font-smoothing:antialiased;text-rendering:optimizeLegibility;}",
    "body::-webkit-scrollbar{width:10px;}body::-webkit-scrollbar-thumb{background:var(--ms-border);border-radius:8px;}",
    "::selection{background:var(--ms-accent-tint);}",
    ".ms-story{max-width:860px;margin:0 auto;padding:44px 44px 110px;}",
    /* ---- hero ------------------------------------------------------------------------------------- */
    ".ms-story>h1{position:relative;font-size:38px;line-height:1.15;letter-spacing:-.025em;font-weight:700;",
    "margin:0 0 10px;padding:26px 26px 22px;border-radius:20px;background:var(--ms-hero);",
    "border:1px solid var(--ms-accent-line);box-shadow:var(--ms-shadow);}",
    ".ms-story>h1:after{content:'';display:block;width:64px;height:4px;border-radius:4px;margin-top:16px;",
    "background:linear-gradient(90deg,var(--ms-accent),var(--ms-accent-2));}",
    ".ms-story p.ms-lede{font-size:19.5px;line-height:1.55;color:var(--ms-ink-soft);margin:0 0 30px;",
    "padding-inline-start:18px;border-inline-start:3px solid var(--ms-accent-line);}",
    /* ---- text ------------------------------------------------------------------------------------- */
    ".ms-story h2{position:relative;font-size:24px;line-height:1.28;letter-spacing:-.01em;font-weight:680;",
    "margin:52px 0 14px;padding-inline-start:16px;}",
    ".ms-story h2:before{content:'';position:absolute;inset-inline-start:0;top:.34em;bottom:.28em;width:5px;",
    "border-radius:5px;background:linear-gradient(180deg,var(--ms-accent),var(--ms-violet));}",
    ".ms-story h3{font-size:18px;margin:30px 0 8px;font-weight:640;color:var(--ms-ink-soft);}",
    ".ms-story p{margin:14px 0;}",
    ".ms-story strong{font-weight:640;}",
    ".ms-story hr{border:none;height:1px;margin:40px 0;",
    "background:linear-gradient(90deg,transparent,var(--ms-border) 20%,var(--ms-border) 80%,transparent);}",
    ".ms-story blockquote{margin:22px 0;padding:14px 18px;border-radius:12px;background:var(--ms-accent-tint);",
    "border-inline-start:3px solid var(--ms-accent);color:var(--ms-ink-soft);}",
    ".ms-story ul,.ms-story ol{padding-inline-start:24px;}",
    ".ms-story li{margin:7px 0;}",
    ".ms-story li::marker{color:var(--ms-accent);}",
    ".ms-story a{color:var(--ms-accent);text-decoration:none;border-bottom:1px solid var(--ms-accent-line);}",
    ".ms-story a:hover{border-bottom-color:var(--ms-accent);}",
    ".ms-story code{background:var(--ms-accent-tint);color:var(--ms-accent);border-radius:5px;",
    "padding:1.5px 6px;font-size:.87em;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;}",
    ".ms-story pre{background:var(--ms-card);border:1px solid var(--ms-border);border-radius:14px;padding:16px;overflow:auto;}",
    ".ms-story pre code{background:none;color:inherit;padding:0;}",
    /* ---- tables ----------------------------------------------------------------------------------- */
    ".ms-story table{border-collapse:separate;border-spacing:0;width:100%;margin:22px 0;font-size:15px;",
    "border:1px solid var(--ms-border);border-radius:14px;overflow:hidden;}",
    ".ms-story th{background:var(--ms-accent-tint);color:var(--ms-ink-soft);font-weight:640;font-size:13px;",
    "letter-spacing:.03em;text-transform:uppercase;}",
    ".ms-story th,.ms-story td{padding:10px 14px;text-align:start;border-bottom:1px solid var(--ms-border);}",
    ".ms-story tr:last-child td{border-bottom:none;}",
    ".ms-story tbody tr:nth-child(even) td{background:rgba(127,140,160,.045);}",
    /* ---- cards (live widgets) --------------------------------------------------------------------- */
    ".ms-card{position:relative;border:1px solid var(--ms-border);background:var(--ms-panel);border-radius:18px;",
    "padding:18px 20px 16px;margin:26px 0;box-shadow:var(--ms-shadow);overflow:hidden;}",
    ".ms-card:before{content:'';position:absolute;inset:0 0 auto 0;height:3px;",
    "background:linear-gradient(90deg,var(--ms-accent),var(--ms-accent-2) 55%,var(--ms-violet));}",
    ".ms-card-head{display:flex;align-items:baseline;justify-content:space-between;gap:12px;margin:2px 0 6px;}",
    ".ms-card-title{font-weight:660;font-size:16.5px;letter-spacing:-.01em;}",
    ".ms-card-sub{color:var(--ms-muted);font-size:12.5px;font-variant-numeric:tabular-nums;}",
    ".ms-plot{width:100%;display:block;margin-top:10px;border-radius:10px;}",
    ".ms-legend{display:flex;flex-wrap:wrap;gap:8px;margin:12px 0 0;font-size:12.5px;}",
    ".ms-legend button{display:inline-flex;align-items:center;gap:7px;background:var(--ms-card);",
    "border:1px solid var(--ms-border);color:var(--ms-ink-soft);font:inherit;font-size:12.5px;",
    "cursor:pointer;padding:4px 10px;border-radius:999px;transition:opacity .12s,transform .12s;}",
    ".ms-legend button:hover{transform:translateY(-1px);}",
    ".ms-legend button[aria-pressed=false]{opacity:.38;}",
    ".ms-swatch{width:9px;height:9px;border-radius:50%;display:inline-block;}",
    /* ---- controls --------------------------------------------------------------------------------- */
    ".ms-controls{display:grid;grid-template-columns:repeat(auto-fit,minmax(196px,1fr));gap:14px 20px;margin:16px 0 4px;}",
    ".ms-control{display:flex;flex-direction:column;gap:5px;font-size:12.5px;color:var(--ms-muted);",
    "background:var(--ms-card);border:1px solid var(--ms-border);border-radius:12px;padding:10px 12px;}",
    ".ms-control-row{display:flex;align-items:center;justify-content:space-between;gap:8px;}",
    ".ms-control strong{color:var(--ms-fg);font-weight:660;font-variant-numeric:tabular-nums;font-size:14px;}",
    /* a range input inherits direction: in an RTL page the browser mirrors it, so dragging right
       would DECREASE the value. Sliders stay LTR: left = min, right = max, in every language. */
    ".ms-control input[type=range]{width:100%;accent-color:var(--ms-accent);direction:ltr;}",
    'html[dir="rtl"] .ms-control input[type=range]{direction:ltr;unicode-bidi:isolate;}',
    ".ms-control select{background:var(--ms-panel);color:var(--ms-fg);border:1px solid var(--ms-border);",
    "border-radius:8px;padding:5px 7px;font:inherit;font-size:13px;}",
    ".ms-control input[type=checkbox]{accent-color:var(--ms-accent);width:16px;height:16px;}",
    ".ms-control input[type=text]{background:var(--ms-panel);color:var(--ms-fg);border:1px solid var(--ms-border);",
    "border-radius:8px;padding:5px 7px;font:inherit;font-size:13px;}",
    /* ---- buttons / status ------------------------------------------------------------------------- */
    ".ms-actions{display:flex;align-items:center;gap:10px;margin-top:14px;flex-wrap:wrap;}",
    ".ms-btn{background:linear-gradient(180deg,var(--ms-accent),color-mix(in srgb,var(--ms-accent) 82%,#000));",
    "color:#fff;border:none;border-radius:10px;padding:8px 16px;font:inherit;font-size:13.5px;font-weight:600;",
    "cursor:pointer;box-shadow:0 1px 2px rgba(16,24,40,.18);transition:transform .1s,filter .12s;}",
    ".ms-btn:hover{filter:brightness(1.06);transform:translateY(-1px);}",
    ".ms-btn:active{transform:translateY(0);}",
    ".ms-btn.secondary{background:transparent;color:var(--ms-ink-soft);border:1px solid var(--ms-border);box-shadow:none;}",
    ".ms-btn.secondary:hover{border-color:var(--ms-accent-line);color:var(--ms-accent);}",
    ".ms-btn:disabled{opacity:.5;cursor:default;transform:none;filter:none;}",
    ".ms-status{margin-inline-start:auto;color:var(--ms-muted);font-size:12px;font-variant-numeric:tabular-nums;}",
    ".ms-status.error{color:var(--ms-warm);font-weight:600;}",
    ".ms-modelnow{display:flex;flex-wrap:wrap;gap:6px;margin:10px 0 0;font-size:11.5px;color:var(--ms-muted);}",
    ".ms-modelnow span{background:var(--ms-accent-tint);color:var(--ms-accent);border-radius:999px;padding:2px 9px;",
    "font-variant-numeric:tabular-nums;}",
    /* ---- kpi tiles -------------------------------------------------------------------------------- */
    ".ms-kpis{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:14px;margin:26px 0;}",
    ".ms-kpi{position:relative;border-radius:16px;padding:14px 16px;background:var(--ms-card);",
    "border:1px solid var(--ms-border);box-shadow:var(--ms-shadow);overflow:hidden;}",
    ".ms-kpi:nth-child(4n+1){background:linear-gradient(160deg,rgba(59,91,219,.12),transparent 70%),var(--ms-card);}",
    ".ms-kpi:nth-child(4n+2){background:linear-gradient(160deg,rgba(12,166,120,.13),transparent 70%),var(--ms-card);}",
    ".ms-kpi:nth-child(4n+3){background:linear-gradient(160deg,rgba(232,89,12,.12),transparent 70%),var(--ms-card);}",
    ".ms-kpi:nth-child(4n+4){background:linear-gradient(160deg,rgba(112,72,232,.13),transparent 70%),var(--ms-card);}",
    ".ms-kpi-label{font-size:11px;color:var(--ms-muted);text-transform:uppercase;letter-spacing:.07em;font-weight:600;}",
    ".ms-kpi-value{font-size:30px;line-height:1.15;font-weight:700;letter-spacing:-.03em;",
    "font-variant-numeric:tabular-nums;margin-top:2px;}",
    ".ms-kpi-note{font-size:11.5px;color:var(--ms-muted);margin-top:2px;}",
    /* ---- misc ------------------------------------------------------------------------------------- */
    ".ms-tip{position:fixed;pointer-events:none;z-index:9999;background:var(--ms-fg);color:var(--ms-bg);",
    "font-size:12px;padding:6px 9px;border-radius:8px;opacity:0;transition:opacity .1s;white-space:nowrap;",
    "box-shadow:0 6px 20px -8px rgba(0,0,0,.5);}",
    ".ms-note{font-size:12.5px;color:var(--ms-muted);margin-top:10px;}",
    ".ms-banner{border-radius:12px;padding:11px 14px;margin:18px 0;font-size:13.5px;",
    "background:rgba(232,89,12,.12);border:1px solid rgba(232,89,12,.35);color:var(--ms-warm);}",
    /* keep mixed Persian/Latin runs from reversing: "infectiousness = 40" stays readable */
    ".ms-control span,.ms-control strong,.ms-modelnow span,.ms-legend button,.ms-status,.ms-card-sub{",
    "unicode-bidi: plaintext;text-align:start;}",
    /* plaintext, not a forced LTR: a Persian caption reads "۲۰۰ تیک", an English one "200 ticks" */
    ".ms-status,.ms-card-sub{unicode-bidi: plaintext;}",
    /* ---- rtl -------------------------------------------------------------------------------------- */
    'html[dir="rtl"] body{text-align:right;}',
    'html[dir="rtl"] .ms-story>h1:after{margin-inline-start:0;margin-inline-end:auto;}',
    'html[dir="rtl"] .ms-status{margin-inline-start:auto;margin-inline-end:0;}',
    'html[dir="rtl"] .ms-legend button{direction:rtl;}',
    'html[dir="rtl"] .ms-card-head{flex-direction:row;}',
    'html[dir="rtl"] .ms-control-row{direction:rtl;}',
    /* ---- responsive / print ----------------------------------------------------------------------- */
    "@media (max-width:680px){.ms-story{padding:26px 18px 72px;}.ms-story>h1{font-size:27px;padding:18px;}",
    ".ms-story p.ms-lede{font-size:17px;}}",
    "@media print{html,body{background:#fff;color:#000;}.ms-actions,.ms-controls,.ms-legend{display:none;}",
    ".ms-card,.ms-kpi{box-shadow:none;}}"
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
    canvas.addEventListener("mouseleave", function () { self.hover = null; hideTip(); self.draw(); });
    window.addEventListener("resize", function () { self.draw(); });
  }

  Chart.prototype.setData = function (x, series) {
    this.hover = null;
    hideTip();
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
    var xScale = niceTicks(xMin, xMax, xTickCount);
    xScale.ticks.forEach(function (t) {
      if (t < xMin - 1e-9 || t > xMax + 1e-9) return;
      var x = padL + plotW * ((t - xMin) / (xMax - xMin));
      ctx.fillStyle = muted; ctx.textAlign = "center";
      ctx.fillText(fmtAxis(t), x, padT + plotH + 14);
    });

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

    if (!this.hover) hideTip();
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
  function hideTip() {
    if (!tipEl) return;
    tipEl.style.opacity = "0";
    tipEl.innerHTML = "";
  }

  // A tooltip is positioned in viewport coordinates: scrolling, resizing or leaving the window must dismiss it,
  // otherwise it stays pinned over the page (it is pointer-events:none, so it cannot be clicked away).
  document.addEventListener("scroll", hideTip, true);
  window.addEventListener("wheel", hideTip, { passive: true });
  window.addEventListener("resize", hideTip);
  document.addEventListener("mouseleave", hideTip);
  document.addEventListener("visibilitychange", hideTip);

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


  /** Shows the parameter values the model actually holds after a run — proof the controls took effect. */
  function renderModelNow(container, values) {
    container.innerHTML = "";
    if (!values) return;
    Object.keys(values).forEach(function (k) {
      var v = values[k];
      var chip = el("span", null, k + " = " + api.num(v));
      container.appendChild(chip);
    });
  }

  function banner(text) {
    var b = el("div", "ms-banner", text);
    b.style.marginInline = "auto";
    return b;
  }

  function buildChart(node) {
    var spec = parseSpec(node, "data-ms-chart");
    if (!spec) return;
    node.className = "ms-card";
    node.innerHTML = "";
    var head = el("div", "ms-card-head");
    head.appendChild(el("div", "ms-card-title", spec.title || "Model dynamics"));
    var sub = el("div", "ms-card-sub", tr("ticksOnly", { n: spec.ticks || 200 }));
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
    var runBtn = el("button", "ms-btn", spec.runLabel || tr("run"));
    var resetBtn = el("button", "ms-btn secondary", tr("reset"));
    actions.appendChild(runBtn); actions.appendChild(resetBtn);
    var status = statusLine(actionStatusHolder(actions));
    node.appendChild(actions);
    var modelNow = el("div", "ms-modelnow");
    node.appendChild(modelNow);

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
      setStatus(status, tr("running"));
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
        node.setAttribute("data-ms-hasdata", "1");
        renderModelNow(modelNow, r.values);
        var ms = Math.round(performance.now() - t0);
        setStatus(status, tr("ticksMs", { n: xs.length, ms: ms }) + (r.warning ? " · " + r.warning : ""));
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
            params[p.key] = p.value;
            controls.appendChild(controlFor(p, function (v) { params[p.key] = v; }));
          }
        });
      });
    });

    api.info().then(function (info) {
      if (!info.ok) {
        var why = (info.errors && info.errors[0] && info.errors[0].message) || info.message || "model not available";
        setStatus(status, why, true);
        controls.innerHTML = "";
        controls.appendChild(banner("This widget could not reach the model: " + why));
        return;
      }
      applyTheme(info.theme);
      var wanted = spec.params || [];
      var list = (info.params || []).filter(function (p) {
        return wanted.length === 0 ? false : wanted.indexOf(p.key) >= 0;
      });
      list.forEach(function (p) {
        params[p.key] = p.value;
        controls.appendChild(controlFor(p, function (v) { params[p.key] = v; }));
      });
      if (!list.length) controls.style.display = "none";
      if (spec.runAtLoad) run();
      else setStatus(status, tr("press"));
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
    head.appendChild(el("div", "ms-card-sub", tr("afterTicks", { metric: tr(spec.metric === "peak" || spec.metric === "mean" ? spec.metric : "final"), n: spec.ticks || 200 })));
    node.appendChild(head);

    var canvas = document.createElement("canvas");
    canvas.className = "ms-plot";
    canvas.style.height = (spec.height || 250) + "px";
    node.appendChild(canvas);
    var bar = new BarChart(canvas);
    var legend = el("div", "ms-legend");
    node.appendChild(legend);
    var actions = el("div", "ms-actions");
    var runBtn = el("button", "ms-btn", spec.runLabel || tr("compare"));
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
        node.setAttribute("data-ms-hasdata", "1");
        setStatus(status, tr("compared", { n: groups.length }));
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

  var booted = false;
  var builtWithBridge = false;

  function buildWidgets() {
    var nodes = document.querySelectorAll("[data-ms-chart],[data-ms-scenarios],[data-ms-monitor]");
    for (var i = 0; i < nodes.length; i++) {
      var n = nodes[i];
      if (n.getAttribute("data-ms-built")) continue;
      n.setAttribute("data-ms-built", "1");
      if (n.hasAttribute("data-ms-chart")) buildChart(n);
      else if (n.hasAttribute("data-ms-scenarios")) buildScenarios(n);
      else if (n.hasAttribute("data-ms-monitor")) buildMonitor(n);
    }
  }

  /** Polls for the Java bridge, then builds (or rebuilds) the widgets. Idempotent. */
  function boot(attempt) {
    injectTheme();
    // boot() is also wired as an event handler, so its first argument may be a DOM event: never treat that
    // as the retry counter, or the widget build fires before the bridge exists.
    var tries = typeof attempt === "number" ? attempt : 0;
    var nodes = document.querySelectorAll("[data-ms-chart],[data-ms-scenarios],[data-ms-monitor]");
    if (!nodes.length) { document.documentElement.setAttribute("data-ms-ready", "1"); return; }

    if (!bridgeUp() && tries < 25) {
      // the app attaches the bridge when the load finishes; do not cry "no model" in the first 3 s
      setTimeout(function () { boot(tries + 1); }, 120);
      return;
    }
    transportUp = bridgeUp();
    var stale = document.querySelectorAll(".ms-banner");
    for (var b = 0; b < stale.length; b++) stale[b].remove();
    if (!transportUp) {
      var message = banner("These widgets need MemoSim: they run the model, so they stay empty in a plain browser. " +
                           "Open this story in MemoSim's Story tab.");
      var first = document.querySelector(".ms-story");
      if (first) first.insertBefore(message, first.firstChild);
    }
    api.info().then(function (info) { if (info && info.ok) applyTheme(info.theme); });
    buildWidgets();
    builtWithBridge = transportUp;
    booted = true;
    document.documentElement.setAttribute("data-ms-ready", "1");
  }

  /**
   * Turns the live page into a self-contained document for sharing or printing.
   *
   * Outside MemoSim nothing can run the model, so a live chart would be an empty box. Each canvas is replaced
   * by a PNG of exactly what it draws now, the interactive furniture (controls, buttons, legend, the bridge
   * script) is removed, and the parameter values the run used stay on the page as chips.
   */
  api.__exportSnapshot = function (opts) {
    var clone = document.documentElement.cloneNode(true);

    var liveCanvases = document.querySelectorAll("canvas.ms-plot");
    var copyCanvases = clone.querySelectorAll("canvas.ms-plot");
    for (var i = 0; i < liveCanvases.length; i++) {
      var live = liveCanvases[i], copy = copyCanvases[i];
      if (!copy) continue;
      var card = live.closest(".ms-card");
      var title = card && card.querySelector(".ms-card-title");
      if (card && card.getAttribute("data-ms-hasdata") === "1") {
        var img = document.createElement("img");
        img.className = "ms-plot";
        img.setAttribute("alt", title ? title.textContent : "chart");
        img.setAttribute("style", copy.getAttribute("style") || "");
        img.setAttribute("src", live.toDataURL("image/png"));
        copy.parentNode.replaceChild(img, copy);
      } else {
        var note = document.createElement("p");
        note.className = "ms-note";
        note.textContent = tr("notRun");
        copy.parentNode.replaceChild(note, copy);
      }
    }

    ["script", ".ms-controls", ".ms-actions", ".ms-legend", ".ms-banner", "#ms-base-style + .ms-banner"]
      .forEach(function (sel) {
        var nodes = clone.querySelectorAll(sel);
        for (var n = 0; n < nodes.length; n++) nodes[n].remove();
      });

    var notes = clone.querySelectorAll(".ms-kpi-note");
    for (var q = 0; q < notes.length; q++)
      if (/click|کلیک|انقر/i.test(notes[q].textContent)) notes[q].textContent = tr("kpiExport");

    var live = clone.querySelectorAll("[data-ms-chart],[data-ms-scenarios],[data-ms-monitor]");
    for (var k = 0; k < live.length; k++) {
      live[k].removeAttribute("data-ms-chart");
      live[k].removeAttribute("data-ms-scenarios");
      live[k].removeAttribute("data-ms-monitor");
      live[k].removeAttribute("data-ms-built");
      live[k].removeAttribute("data-ms-hasdata");
    }

    var body = clone.querySelector("body");
    if (body) {
      var footer = document.createElement("p");
      footer.className = "ms-note";
      footer.style.marginTop = "32px";
      footer.textContent = tr("snapshot") + (opts && opts.when ? " · " + opts.when : "") + tr("snapshotNote");
      body.appendChild(footer);
    }

    return "<!DOCTYPE html>\n" + clone.outerHTML;
  };

  /** Called by MemoSim right after it attaches the bridge (Java -> JS). */
  api.__bridgeReady = function () {
    if (!bridgeUp()) return;
    transportUp = true;
    if (builtWithBridge) return;               // widgets already talk to the model, do not rebuild them
    var built = document.querySelectorAll("[data-ms-built]");   // they were built "offline": rebuild them
    for (var i = 0; i < built.length; i++) built[i].removeAttribute("data-ms-built");
    boot(25);
  };

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", function () { boot(0); });
  else boot(0);
})();
