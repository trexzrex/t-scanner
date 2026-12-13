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
})();
