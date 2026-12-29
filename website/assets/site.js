/* Meeru landing page — progressive enhancement. Deferred; no dependencies; no network requests. */
(function () {
  "use strict";

  var doc = document;
  var root = doc.documentElement;
  var STORAGE_KEY = "meeru-theme";
  var THEMES = {
    red:     { name: "Racing Red", color: "#FF3B4E", tagline: "Track-bred crimson glow" },
    blue:    { name: "Ice Blue",   color: "#39B8FF", tagline: "Glacier cyan clarity" },
    amber:   { name: "Amber",      color: "#FFB020", tagline: "Warm golden instrument light" },
    violet:  { name: "Violet",     color: "#A56BFF", tagline: "Royal midnight amethyst" },
    ember:   { name: "Ember",      color: "#FF6A2B", tagline: "Sunset copper fire" },
    green:   { name: "Green",      color: "#2EE68A", tagline: "Emerald electric calm" },
    classic: { name: "Classic",    color: "#C9CED6", tagline: "Monochrome OEM silver" }
  };
  var THEME_KEYS = Object.keys(THEMES);
  var reduceMotion = !!(window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches);

  function $(sel, ctx) { return (ctx || doc).querySelector(sel); }
  function $all(sel, ctx) { return Array.prototype.slice.call((ctx || doc).querySelectorAll(sel)); }

  /* ---------- 1. Theme switching ---------- */
  var themeMeta = $('meta[name="theme-color"]');
  var heroCar = $("[data-hero-car]");
  var themeStatus = $("[data-theme-status]");
  var themeButtons = $all("[data-set-theme]");

  function readStoredTheme() {
    try {
      var v = window.localStorage.getItem(STORAGE_KEY);
      return THEME_KEYS.indexOf(v) >= 0 ? v : null;
    } catch (e) { return null; }
  }

  function storeTheme(key) {
    try { window.localStorage.setItem(STORAGE_KEY, key); } catch (e) { /* private mode or file:// restrictions */ }
  }

  function applyTheme(key, opts) {
    opts = opts || {};
    if (!THEMES[key]) key = "red";
    root.setAttribute("data-theme", key);
    if (themeMeta) themeMeta.setAttribute("content", THEMES[key].color);
    if (heroCar) heroCar.setAttribute("src", "assets/img/cars/civic-" + key + ".svg");
    themeButtons.forEach(function (btn) {
      btn.setAttribute("aria-pressed", btn.getAttribute("data-set-theme") === key ? "true" : "false");
    });
    if (opts.persist !== false) storeTheme(key);
    if (opts.announce && themeStatus) {
      themeStatus.textContent = "Theme preview: " + THEMES[key].name + " — " + THEMES[key].tagline + ".";
    }
  }

  themeButtons.forEach(function (btn) {
    btn.addEventListener("click", function () {
      applyTheme(btn.getAttribute("data-set-theme"), { persist: true, announce: true });
    });
  });

  var initialTheme = readStoredTheme() || root.getAttribute("data-theme") || "red";
  applyTheme(initialTheme, { persist: false, announce: false });

  /* Warm the other car drawings once the page is idle so theme switches feel instant. */
  function preloadCars() {
    THEME_KEYS.forEach(function (key) {
      if (key === initialTheme) return;
      var img = new Image();
      img.src = "assets/img/cars/civic-" + key + ".svg";
    });
  }
  if ("requestIdleCallback" in window) window.requestIdleCallback(preloadCars, { timeout: 3000 });
  else window.setTimeout(preloadCars, 1200);

  /* ---------- 2. Live clock, date and greeting inside the dashboard ---------- */
  var clockEl = $("[data-dash-clock]");
  var dateEl = $("[data-dash-date]");
  var greetEl = $("[data-dash-greeting]");
  var DAYS = ["Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"];
  var MONTHS = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"];

  function pad2(n) { return n < 10 ? "0" + n : "" + n; }

  function updateClock() {
    var now = new Date();
    var h = now.getHours();
    var greeting = h < 5 ? "Good night" : h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : h < 21 ? "Good evening" : "Good night";
    if (clockEl) clockEl.textContent = pad2(h) + ":" + pad2(now.getMinutes());
    if (dateEl) dateEl.textContent = DAYS[now.getDay()] + ", " + now.getDate() + " " + MONTHS[now.getMonth()];
    if (greetEl) greetEl.textContent = greeting + " · Honda Civic X";
  }
  updateClock();
  window.setInterval(updateClock, 15000);

  /* ---------- 3. Scale the 1280×720 dashboard to fit its viewport ---------- */
  var dashViewport = $("[data-dash-viewport]");
  var dash = $("[data-dash]");
  function fitDash() {
    if (!dashViewport || !dash) return;
    var w = dashViewport.clientWidth;
    if (!w) return;
    dash.style.transform = "scale(" + (w / 1280) + ")";
  }
  fitDash();
  if ("ResizeObserver" in window && dashViewport) {
    new ResizeObserver(fitDash).observe(dashViewport);
  }
  window.addEventListener("resize", fitDash, { passive: true });
  window.addEventListener("load", fitDash);
  if (doc.fonts && doc.fonts.ready) doc.fonts.ready.then(fitDash).catch(function () {});

  /* ---------- 4. Mobile navigation ---------- */
  var header = $("[data-header]");
  var navToggle = $("[data-nav-toggle]");
  var siteNav = $("#site-nav");

  function setNav(open) {
    if (!header || !navToggle) return;
    header.classList.toggle("nav-open", open);
    navToggle.setAttribute("aria-expanded", open ? "true" : "false");
    navToggle.setAttribute("aria-label", open ? "Close menu" : "Open menu");
  }

  if (navToggle && header) {
    navToggle.addEventListener("click", function (ev) {
      ev.stopPropagation();
      setNav(!header.classList.contains("nav-open"));
    });
    if (siteNav) {
      siteNav.addEventListener("click", function (ev) {
        if (ev.target && ev.target.closest && ev.target.closest("a")) setNav(false);
      });
    }
    doc.addEventListener("click", function (ev) {
      if (header.classList.contains("nav-open") && !header.contains(ev.target)) setNav(false);
    });
    doc.addEventListener("keydown", function (ev) {
      if (ev.key === "Escape" && header.classList.contains("nav-open")) {
        setNav(false);
        navToggle.focus();
      }
    });
    window.addEventListener("resize", function () {
      if (window.innerWidth > 1120 && header.classList.contains("nav-open")) setNav(false);
    }, { passive: true });
  }

  /* ---------- 5. Header elevation on scroll ---------- */
  if (header) {
    var lastState = null;
    var onScroll = function () {
      var scrolled = window.scrollY > 8;
      if (scrolled === lastState) return;
      lastState = scrolled;
      header.classList.toggle("is-scrolled", scrolled);
    };
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
  }

  /* ---------- 6. FAQ accordions: one open at a time ---------- */
  var faqList = $("[data-faq]");
  if (faqList) {
    var items = $all("details.faq-item", faqList);
    items.forEach(function (item) {
      item.addEventListener("toggle", function () {
        if (!item.open) return;
        items.forEach(function (other) {
          if (other !== item && other.open) other.open = false;
        });
      });
    });
  }

  /* ---------- 7. Reveal on scroll ---------- */
  var revealEls = $all(".reveal");
  if (reduceMotion || !("IntersectionObserver" in window)) {
    revealEls.forEach(function (el) { el.classList.add("is-visible"); });
  } else {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (entry) {
        if (entry.isIntersecting) {
          entry.target.classList.add("is-visible");
          io.unobserve(entry.target);
        }
      });
    }, { rootMargin: "0px 0px -7% 0px", threshold: 0.06 });
    revealEls.forEach(function (el) { io.observe(el); });
  }

  /* ---------- 8. Copy the APK SHA-256 ---------- */
  var copyBtn = $("[data-copy-hash]");
  var hashEl = $("[data-hash]");
  if (copyBtn && hashEl) {
    var resetTimer = null;
    var flash = function (label, ok) {
      copyBtn.textContent = label;
      copyBtn.classList.toggle("copied", !!ok);
      window.clearTimeout(resetTimer);
      resetTimer = window.setTimeout(function () {
        copyBtn.textContent = "Copy";
        copyBtn.classList.remove("copied");
      }, 1900);
    };
    var legacyCopy = function (text) {
      var ta = doc.createElement("textarea");
      ta.value = text;
      ta.setAttribute("readonly", "");
      ta.style.position = "fixed";
      ta.style.left = "-9999px";
      ta.style.top = "0";
      doc.body.appendChild(ta);
      ta.select();
      var ok = false;
      try { ok = doc.execCommand("copy"); } catch (e) { ok = false; }
      doc.body.removeChild(ta);
      return ok;
    };
    copyBtn.addEventListener("click", function () {
      var text = (hashEl.textContent || "").trim();
      var fallback = function () {
        var ok = legacyCopy(text);
        flash(ok ? "Copied" : "Press Ctrl+C", ok);
      };
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(function () { flash("Copied", true); }, fallback);
      } else {
        fallback();
      }
    });
  }

  /* ---------- 9. Footer year ---------- */
  $all("[data-year]").forEach(function (el) { el.textContent = String(new Date().getFullYear()); });

  /* ---------- 10. "Watch the tour" starts the silent showcase ---------- */
  var tourVideo = $("[data-showcase]");
  $all("[data-watch-tour]").forEach(function (link) {
    link.addEventListener("click", function () {
      if (!tourVideo) return;
      window.setTimeout(function () {
        var p = tourVideo.play();
        if (p && typeof p.catch === "function") p.catch(function () { /* user can press play */ });
      }, reduceMotion ? 0 : 450);
    });
  });
})();
