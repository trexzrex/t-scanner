/* T-Scanner landing page.
   Two jobs: swap the language, and draw the tool catalogue from the app's own
   list. The words live in the markup, with the English in a data-en attribute;
   the catalogue comes from assets/tools.js, which the generator writes from
   the app's Tools.kt and ToolText.kt. */

(function () {
  "use strict";

  var LANG_KEY = "tscanner.lang";
  var data = window.TSCANNER_TOOLS || { sections: [], tools: [] };
  var icons = window.TSCANNER_ICONS || {};
  var lang = "id";

  /* ---------- language ---------- */

  function store(key, value) {
    try {
      window.localStorage.setItem(key, value);
    } catch (e) {
      /* a private window: the choice just does not survive the visit */
    }
  }

  function read(key) {
    try {
      return window.localStorage.getItem(key);
    } catch (e) {
      return null;
    }
  }

  /* The Indonesian words are what the markup says. The English sits in a
     data-en attribute. On the first pass the original wording is kept in a
     data-id attribute, so switching back and forth never loses it. */
  function remember(root) {
    var nodes = root.querySelectorAll("[data-en]");
    for (var i = 0; i < nodes.length; i++) {
      var node = nodes[i];
      if (!node.hasAttribute("data-id")) {
        node.setAttribute("data-id", node.innerHTML);
      }
    }
    var placeholders = root.querySelectorAll("[data-en-placeholder]");
    for (var j = 0; j < placeholders.length; j++) {
      var field = placeholders[j];
      if (!field.hasAttribute("placeholder-id")) {
        field.setAttribute("placeholder-id", field.getAttribute("placeholder") || "");
      }
    }
  }

  function translate(root) {
    var nodes = root.querySelectorAll("[data-en]");
    for (var i = 0; i < nodes.length; i++) {
      var node = nodes[i];
      var text = lang === "en" ? node.getAttribute("data-en") : node.getAttribute("data-id");
      if (text) node.innerHTML = text;
    }
    var placeholders = root.querySelectorAll("[data-en-placeholder]");
    for (var j = 0; j < placeholders.length; j++) {
      var field = placeholders[j];
      field.setAttribute("placeholder", lang === "en"
        ? field.getAttribute("data-en-placeholder")
        : field.getAttribute("placeholder-id"));
    }
  }

  function setLang(next) {
    lang = next;
    document.documentElement.lang = next;
    var buttons = document.querySelectorAll(".lang button");
    for (var i = 0; i < buttons.length; i++) {
      buttons[i].setAttribute("aria-pressed", buttons[i].getAttribute("data-lang") === next ? "true" : "false");
    }
    translate(document);
    buildChips();
    store(LANG_KEY, next);
    render();
  }

  /* ---------- catalogue ---------- */

  var grid = document.getElementById("tools");
  var chips = document.getElementById("chips");
  var search = document.getElementById("q");
  var empty = document.getElementById("empty");
  var count = document.getElementById("count");
  var showAll = document.getElementById("show-all");
  var showAllLabel = document.getElementById("show-all-label");
  var section = -1; /* -1 is every section */
  var query = "";
  var expanded = false;
  var MOBILE_LIMIT = 10;
  var narrow = window.matchMedia("(max-width: 620px)");

  function isNarrow() {
    return narrow.matches;
  }

  function word(tool, kind) {
    return tool[kind][lang] || tool[kind].id || "";
  }

  function matches(tool) {
    if (section >= 0 && tool.section !== section) return false;
    if (!query) return true;
    var haystack = (word(tool, "title") + " " + word(tool, "desc")).toLowerCase();
    return haystack.indexOf(query) >= 0;
  }

  function buildChip(label, index, pressed) {
    var button = document.createElement("button");
    button.type = "button";
    button.className = "chip";
    button.textContent = label;
    button.setAttribute("aria-pressed", pressed ? "true" : "false");
    button.setAttribute("data-section", String(index));
    button.addEventListener("click", function () {
      section = index;
      var all = chips.querySelectorAll(".chip");
      for (var i = 0; i < all.length; i++) {
        all[i].setAttribute("aria-pressed", all[i] === button ? "true" : "false");
      }
      render();
    });
    return button;
  }

  function buildChips() {
    chips.textContent = "";
    chips.appendChild(buildChip(lang === "en" ? "All tools" : "Semua alat", -1, true));
    for (var i = 0; i < data.sections.length; i++) {
      var label = lang === "en" ? data.sections[i].en : data.sections[i].id;
      chips.appendChild(buildChip(label, i, false));
    }
  }

  function buildTool(tool) {
    var card = document.createElement("article");
    card.className = "tool";

    var icon = document.createElement("div");
    icon.className = "ico";
    /* The drawing goes in as markup, not as an image: the stroke is
       currentColor, so it has to sit in the page to take the page's colour. */
    icon.innerHTML = icons[tool.icon] || "";
    card.appendChild(icon);

    var body = document.createElement("div");
    var title = document.createElement("b");
    title.textContent = word(tool, "title");
    var note = document.createElement("span");
    note.textContent = word(tool, "desc");
    body.appendChild(title);
    body.appendChild(note);
    card.appendChild(body);
    return card;
  }

  function render() {
    if (!grid) return;
    grid.textContent = "";
    var list = [];
    for (var i = 0; i < data.tools.length; i++) {
      if (matches(data.tools[i])) list.push(data.tools[i]);
    }
    /* On a phone the catalogue starts short: ten cards and a way to see
       the rest. The filter and the search box still reach every tool. */
    var limit = isNarrow() && !expanded ? MOBILE_LIMIT : list.length;
    for (var j = 0; j < list.length && j < limit; j++) {
      grid.appendChild(buildTool(list[j]));
    }
    var shown = Math.min(list.length, limit);
    if (empty) empty.hidden = list.length !== 0;
    if (count) {
      count.textContent = lang === "en"
        ? shown + " of " + data.tools.length + " tools"
        : shown + " dari " + data.tools.length + " alat";
    }
    if (showAll) {
      var left = list.length - shown;
      showAll.hidden = !(isNarrow() && !expanded && left > 0);
      if (!showAll.hidden && showAllLabel) {
        showAllLabel.textContent = lang === "en"
          ? "Show all " + list.length + " tools"
          : "Tampilkan semua " + list.length + " alat";
      }
    }
    scheduleRefresh();
  }

  /* The catalogue changes height, so the scroll triggers have to know again. */
  var refreshTimer = null;
  // Finish a pending language/catalogue refresh before the browser starts an anchor scroll.
  document.addEventListener('click', function (event) {
    if (refreshTimer && event.target.closest('a[href^="#"]')) {
      clearTimeout(refreshTimer);
      refreshTimer = null;
      window.ScrollTrigger.refresh();
    }
  }, true);
  function scheduleRefresh() {
    if (!window.ScrollTrigger || refreshTimer) return;
    refreshTimer = setTimeout(function () {
      refreshTimer = null;
      window.ScrollTrigger.refresh();
    }, 200);
  }

  if (showAll) {
    showAll.addEventListener("click", function () {
      expanded = true;
      render();
    });
  }

  /* Crossing the breakpoint turns the long list back on, or hides it again. */
  var onNarrow = function () { render(); };
  if (narrow.addEventListener) narrow.addEventListener("change", onNarrow);
  else if (narrow.addListener) narrow.addListener(onNarrow);

  /* ---------- mobile menu ---------- */

  var header = document.querySelector("header.site");
  var toggle = document.querySelector(".nav-toggle");
  var nav = document.getElementById("nav");

  function setMenu(open) {
    if (!header || !toggle) return;
    header.classList.toggle("menu-open", open);
    toggle.setAttribute("aria-expanded", open ? "true" : "false");
    toggle.setAttribute("aria-label", open ? "Tutup menu" : "Menu");
  }

  if (toggle) {
    toggle.addEventListener("click", function () {
      setMenu(!header.classList.contains("menu-open"));
    });
  }
  if (nav) {
    nav.addEventListener("click", function (event) {
      if (event.target.closest("a")) setMenu(false);
    });
  }
  document.addEventListener("keydown", function (event) {
    if (event.key === "Escape") setMenu(false);
  });
  document.addEventListener("click", function (event) {
    if (!header || !header.classList.contains("menu-open")) return;
    if (!event.target.closest("header.site")) setMenu(false);
  });
  window.addEventListener("resize", function () {
    if (window.innerWidth > 960) setMenu(false);
  });

  /* ---------- start ---------- */

  var saved = read(LANG_KEY);
  if (saved !== "en" && saved !== "id") {
    saved = (navigator.language || "id").toLowerCase().indexOf("en") === 0 ? "en" : "id";
  }

  var buttons = document.querySelectorAll(".lang button");
  for (var i = 0; i < buttons.length; i++) {
    (function (button) {
      button.addEventListener("click", function () {
        setLang(button.getAttribute("data-lang"));
      });
    })(buttons[i]);
  }

  if (search) {
    search.addEventListener("input", function () {
      query = search.value.trim().toLowerCase();
      render();
    });
  }

  buildChips();
  remember(document);
  setLang(saved);

  /* ---------- motion ---------- */

  /* Two independent pieces: GSAP moves things in, and a small smoother makes
     the wheel glide instead of snap. Both stand down when the visitor asks
     for less motion, so the page is always readable without them. */

  var still = window.matchMedia("(prefers-reduced-motion: reduce)");
  var animated = window.gsap && window.ScrollTrigger && !still.matches;

  if (animated) {
    window.gsap.registerPlugin(window.ScrollTrigger);
    heroIntro();
    scrollReveals();
    phoneDrift();
    numberCounts();
    window.addEventListener("load", function () {
      window.ScrollTrigger.refresh();
    });
  }
  if (!still.matches) smoothScroll();

  function heroIntro() {
    var g = window.gsap;
    var tl = g.timeline({ defaults: { duration: .75, ease: "power3.out" } });
    tl.from(".hero .eyebrow", { y: 16, opacity: 0 })
      .from(".hero h1", { y: 24, opacity: 0 }, "-=.4")
      .from(".hero .lede", { y: 18, opacity: 0 }, "-=.45")
      .from(".hero-actions .btn", { y: 14, opacity: 0, stagger: .08, clearProps: "transform" }, "-=.4")
      .from(".hero-note", { opacity: 0 }, "-=.4")
      .from(".changes-link", { y: 12, opacity: 0, duration: .55 }, "-=.55")
      .from(".pill-row .pill", { y: 10, opacity: 0, stagger: .06 }, "-=.35")
      .from(".hero .phone", { y: 36, opacity: 0, scale: .96, duration: .9 }, "-=.7");
  }

  function scrollReveals() {
    var g = window.gsap;
    var selector = ".section-head, .band-item, .dl-card, .shot, .number, #changelog h3, #changelog details";
    g.set(selector, { opacity: 0, y: 22 });
    window.ScrollTrigger.batch(selector, {
      start: "top 88%",
      once: true,
      batchMax: 8,
      onEnter: function (batch) {
        g.to(batch, { opacity: 1, y: 0, duration: .7, ease: "power2.out", stagger: .07, overwrite: true });
      }
    });
  }

  function phoneDrift() {
    window.gsap.to(".hero .phone", {
      yPercent: -6,
      ease: "none",
      scrollTrigger: { trigger: ".hero", start: "top top", end: "bottom top", scrub: .5 }
    });
  }

  function numberCounts() {
    var g = window.gsap;
    var nodes = document.querySelectorAll(".number b");
    for (var i = 0; i < nodes.length; i++) {
      (function (node) {
        var match = /^(\D*)(\d+)(\D*)$/.exec(node.textContent);
        if (!match || parseInt(match[2], 10) === 0) return;
        var end = parseInt(match[2], 10);
        var state = { value: 0 };
        g.to(state, {
          value: end,
          duration: 1.1,
          ease: "power1.out",
          snap: { value: 1 },
          onUpdate: function () {
            node.textContent = match[1] + Math.round(state.value) + match[3];
          },
          scrollTrigger: { trigger: node, start: "top 92%", once: true }
        });
      })(nodes[i]);
    }
  }

  /* A little inertia on the wheel, on pointer devices only: touch screens
     already glide, and a hijacked scroll feels wrong elsewhere. */
  function smoothScroll() {
    if (!window.matchMedia("(pointer: fine)").matches) return;
    var current = window.scrollY;
    var target = window.scrollY;
    var frame = null;
    var EASE = .14;

    function clamp(value) {
      var max = document.documentElement.scrollHeight - window.innerHeight;
      return Math.max(0, Math.min(max, value));
    }

    function step() {
      var diff = target - current;
      if (Math.abs(diff) < .4) {
        current = target;
        window.scrollTo(0, current);
        frame = null;
        return;
      }
      current += diff * EASE;
      window.scrollTo(0, current);
      frame = window.requestAnimationFrame(step);
    }

    function glide(to) {
      target = clamp(to);
      if (!frame) frame = window.requestAnimationFrame(step);
    }

    /* The smoother owns the scroll while it runs, so the browser's own
       smoothing must not add a second easing on top. */
    document.documentElement.classList.add("js-scroll");

    window.addEventListener("wheel", function (event) {
      if (event.ctrlKey) return; /* pinch zoom stays native */
      if (event.target.closest && event.target.closest(".chips")) return;
      event.preventDefault();
      glide(window.scrollY + event.deltaY);
    }, { passive: false });

    /* Anchors, keyboard and the scrollbar move the page natively; the
       smoother follows so the next wheel turn starts from where we are. */
    window.addEventListener("scroll", function () {
      if (frame) return;
      current = target = window.scrollY;
    }, { passive: true });

    document.addEventListener("click", function (event) {
      var link = event.target.closest && event.target.closest('a[href^="#"]');
      if (!link) return;
      var hash = link.getAttribute("href");
      if (!hash || hash === "#") return;
      var el = document.querySelector(hash);
      if (!el) return;
      event.preventDefault();
      history.replaceState(null, "", hash);
      glide(window.scrollY + el.getBoundingClientRect().top - 72);
    });
  }
})();
