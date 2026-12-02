/* KADHA shared behaviour for the Stitch pages (index, collections, product).
   Everything here runs in the browser and saves to localStorage. Payment, email and
   concierge requests are demo flows: they confirm on screen but do not send anything. */
(function () {
  "use strict";

  var CART_KEY = "kadha-cart";
  var WISH_KEY = "kadha-wishlist";
  var PRODUCT = "product.html";
  var CATALOG = "collections.html";
  var PHONE = "+91 (0) 80 4920 1888";
  var PAGE = (window.location.pathname.split("/").pop() || "index.html");
  var IS_CATALOG = PAGE.indexOf("collections") !== -1;
  var IS_PRODUCT = PAGE.indexOf("product") !== -1;
  var IS_HOME = !IS_CATALOG && !IS_PRODUCT;

  // ---------- helpers ----------
  function $(sel, root) { return (root || document).querySelector(sel); }
  function $$(sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); }
  function el(tag, cls, text) {
    var n = document.createElement(tag);
    if (cls) n.className = cls;
    if (text !== undefined) n.textContent = text;
    return n;
  }
  function esc(s) {
    return String(s).replace(/[&<>"]/g, function (c) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;" }[c];
    });
  }
  function clean(s) { return String(s || "").replace(/\s+/g, " ").trim(); }
  function read(key, fallback) {
    try { var v = JSON.parse(localStorage.getItem(key)); return v === null ? fallback : v; } catch (e) { return fallback; }
  }
  function write(key, value) {
    try { localStorage.setItem(key, JSON.stringify(value)); } catch (e) { /* storage unavailable */ }
  }
  function money(n) { return "₹" + Math.round(n).toLocaleString("en-IN"); }

  // Cart: { name: { qty, price } }. Older saves stored plain numbers.
  var cart = read(CART_KEY, {});
  Object.keys(cart).forEach(function (k) {
    if (typeof cart[k] === "number") cart[k] = { qty: cart[k], price: 0 };
  });
  var wishlist = read(WISH_KEY, []);

  function cardOf(node) { return node.closest(".group") || node.closest("section") || document.body; }
  function nameOf(node) {
    var t = cardOf(node).querySelector("h1, h3, h4");
    return t ? clean(t.textContent) : clean(document.title);
  }
  function priceOf(node) {
    var m = (cardOf(node).textContent || "").match(/₹\s?([\d,]+)/);
    return m ? Number(m[1].replace(/,/g, "")) : 0;
  }

  // ---------- styles ----------
  var css = [
    "@keyframes kadha-marquee{from{transform:translateX(0)}to{transform:translateX(-50%)}}",
    ".kadha-marquee{overflow:hidden;width:100%;justify-content:flex-start!important}",
    ".kadha-track{display:flex;width:max-content;animation:kadha-marquee 34s linear infinite;white-space:nowrap}",
    ".kadha-marquee:hover .kadha-track{animation-play-state:paused}",
    ".kadha-set{display:flex;align-items:center;gap:3rem;padding-right:3rem;white-space:nowrap}",
    "header > div:nth-of-type(2){display:flex!important;justify-content:space-between;align-items:center;position:relative;gap:1.5rem;}",
    "header > div:nth-of-type(2) > nav{order:1;flex:1;justify-content:center;gap:0.9rem!important;flex-wrap:nowrap!important;}",
    "header > div:nth-of-type(2) > nav a{white-space:nowrap;letter-spacing:0.06em;font-size:0.72rem;line-height:1.3;}",
    "header > div:nth-of-type(2) > div:nth-of-type(1){order:0;flex-shrink:0;text-align:left;margin-left:-3rem;position:static!important;transform:none!important;}",
    "header > div:nth-of-type(2) > div:nth-of-type(1) span{white-space:nowrap;}",
    "header > div:nth-of-type(2) > div:nth-of-type(2){order:2;margin-left:auto;gap:0.9rem!important;align-items:center!important;}",
    "header > div:nth-of-type(2) > div:nth-of-type(2) > *{align-self:center;}",
    "header > div:nth-of-type(2) > div:nth-of-type(2) img{display:block;width:1.75rem;height:1.75rem;margin:0;}",
    "header [class~='xl:inline']{display:none!important;}",
    ".kd-overlay{position:fixed;inset:0;background:rgba(28,28,24,.45);opacity:0;pointer-events:none;transition:opacity .3s;z-index:90}",
    ".kd-overlay.show{opacity:1;pointer-events:auto}",
    ".kd-panel{position:fixed;top:0;right:0;height:100%;width:min(420px,100%);background:#FFFDF9;transform:translateX(100%);transition:transform .35s ease;z-index:100;display:flex;flex-direction:column;box-shadow:-10px 0 40px rgba(84,20,36,.12);font-family:'Plus Jakarta Sans',system-ui,sans-serif;color:#231E1F}",
    ".kd-panel.open{transform:none}",
    ".kd-head{display:flex;justify-content:space-between;align-items:center;padding:1.25rem 1.5rem;border-bottom:1px solid rgba(197,160,89,.35)}",
    ".kd-head h2{font-family:'Playfair Display',Georgia,serif;font-size:1.5rem;color:#541424;margin:0;font-weight:500}",
    ".kd-x{background:none;border:0;font-size:1.8rem;line-height:1;cursor:pointer;color:#231E1F}",
    ".kd-body{flex:1;overflow:auto;padding:1.25rem 1.5rem;display:flex;flex-direction:column;gap:1rem}",
    ".kd-btn{background:#541424;color:#FFFDF9;border:0;padding:.85rem 1.5rem;text-transform:uppercase;letter-spacing:.15em;font-size:11px;font-weight:600;cursor:pointer;border-radius:4px;width:100%}",
    ".kd-btn:hover{background:#47111E}",
    ".kd-btn.ghost{background:transparent;color:#541424;border:1px solid #C5A059}",
    ".kd-row{display:flex;gap:1rem;align-items:center;padding:.9rem 0;border-bottom:1px solid rgba(197,160,89,.25)}",
    ".kd-grow{flex:1}",
    ".kd-qty{display:flex;align-items:center;gap:.4rem}",
    ".kd-qty button{width:28px;height:28px;border:1px solid #C5A059;background:none;cursor:pointer}",
    ".kd-input{width:100%;padding:.7rem .9rem;border:1px solid #D8CFBF;border-radius:4px;background:#fff;font:inherit}",
    ".kd-muted{color:#6b6b6b;font-size:.9rem;margin:0}",
    ".kd-link{color:#541424;text-decoration:none;font-weight:600}",
    ".kd-toast{position:fixed;left:50%;bottom:2rem;transform:translate(-50%,20px);background:#541424;color:#FFFDF9;padding:.8rem 1.4rem;border-radius:4px;opacity:0;transition:all .3s;z-index:120;pointer-events:none;font-size:.9rem}",
    ".kd-toast.show{opacity:1;transform:translate(-50%,0)}",
    ".kd-lightbox{position:fixed;inset:0;background:rgba(20,10,12,.88);display:flex;align-items:center;justify-content:center;z-index:110;cursor:zoom-out;padding:2rem}",
    ".kd-lightbox img{max-width:min(900px,95vw);max-height:90vh;object-fit:contain;border-radius:4px}",
    ".kd-active{outline:2px solid #541424;outline-offset:2px}"
  ].join("");
  var styleTag = el("style");
  styleTag.textContent = css;
  document.head.appendChild(styleTag);

  // ---------- header layout ----------
  function fixHeaderLayout() {
    var row = $("header > div:nth-of-type(2)");
    if (!row || row.dataset.fixed) return;
    row.dataset.fixed = "1";
    var brand = row.querySelector(":scope > div:nth-of-type(1)");
    var actions = row.querySelector(":scope > div:nth-of-type(2)");
    var avatar = brand && brand.querySelector("img");
    if (avatar && actions) actions.appendChild(avatar);
  }

  // ---------- top bar marquee ----------
  function scrollTopBar() {
    var bar = $("header .bg-primary");
    var inner = bar && bar.firstElementChild;
    if (!inner || inner.dataset.marquee) return;
    inner.dataset.marquee = "1";
    var items = Array.prototype.slice.call(inner.children);
    var track = el("div", "kadha-track");
    [0, 1].forEach(function () {
      var set = el("div", "kadha-set");
      items.forEach(function (item) { set.appendChild(item.cloneNode(true)); });
      track.appendChild(set);
    });
    inner.classList.add("kadha-marquee");
    inner.textContent = "";
    inner.appendChild(track);
  }

  // ---------- toast ----------
  var toastEl = null;
  function toast(msg) {
    if (!toastEl) {
      toastEl = el("div", "kd-toast");
      document.body.appendChild(toastEl);
    }
    toastEl.textContent = msg;
    toastEl.classList.add("show");
    clearTimeout(toastEl._t);
    toastEl._t = setTimeout(function () { toastEl.classList.remove("show"); }, 2400);
  }

  // ---------- side panel ----------
  var overlay = null, panel = null, panelTitle = null, panelBody = null, currentRender = null;
  function buildPanel() {
    overlay = el("div", "kd-overlay");
    overlay.addEventListener("click", closePanel);
    panel = el("aside", "kd-panel");
    panel.setAttribute("role", "dialog");
    var head = el("div", "kd-head");
    panelTitle = el("h2");
    var close = el("button", "kd-x", "×");
    close.setAttribute("aria-label", "Close");
    close.addEventListener("click", closePanel);
    head.append(panelTitle, close);
    panelBody = el("div", "kd-body");
    panel.append(head, panelBody);
    document.body.append(overlay, panel);
  }
  function renderPanel() {
    if (!currentRender) return;
    panelBody.innerHTML = "";
    panelBody.appendChild(currentRender());
  }
  function openPanel(title, render) {
    if (!panel) buildPanel();
    panelTitle.textContent = title;
    currentRender = render;
    renderPanel();
    overlay.classList.add("show");
    panel.classList.add("open");
  }
  function closePanel() {
    if (!panel) return;
    overlay.classList.remove("show");
    panel.classList.remove("open");
    currentRender = null;
  }

  // ---------- counts ----------
  function setNumber(node, pattern, value) {
    var walker = document.createTreeWalker(node, NodeFilter.SHOW_TEXT);
    var t;
    while ((t = walker.nextNode())) {
      if (pattern.test(t.nodeValue)) { t.nodeValue = t.nodeValue.replace(/\d+|\(\d+\)/, value); return; }
    }
  }
  function updateCounts() {
    var qty = 0;
    Object.keys(cart).forEach(function (k) { qty += cart[k].qty; });
    $$("header button").forEach(function (btn) {
      var label = btn.getAttribute("aria-label") || "";
      if (label === "Wishlist") setNumber(btn, /^\s*\d+\s*$/, String(wishlist.length));
      if (label === "Shopping bag") setNumber(btn, /\(\d+\)/, "(" + qty + ")");
    });
  }

  // ---------- cart and wishlist ----------
  function addToCart(name, price, id) {
    var prev = cart[name];
    cart[name] = { qty: (prev ? prev.qty : 0) + 1, price: price || (prev ? prev.price : 0), id: id || (prev ? prev.id : null) };
    write(CART_KEY, cart);
    updateCounts();
    toast("Added to your bag");
  }
  function changeQty(name, delta) {
    if (!cart[name]) return;
    cart[name].qty += delta;
    if (cart[name].qty <= 0) delete cart[name];
    write(CART_KEY, cart);
    updateCounts();
  }
  function removeLine(name) {
    delete cart[name];
    write(CART_KEY, cart);
    updateCounts();
  }
  function toggleWish(name) {
    var i = wishlist.indexOf(name);
    if (i === -1) wishlist.push(name); else wishlist.splice(i, 1);
    write(WISH_KEY, wishlist);
    updateCounts();
    return i === -1;
  }
  function setHeart(btn, saved) {
    var icon = btn.querySelector(".material-symbols-outlined");
    if (icon) icon.style.fontVariationSettings = saved ? "'FILL' 1" : "'FILL' 0";
    btn.setAttribute("aria-pressed", String(saved));
  }

  function button(label, onClick, ghost) {
    var b = el("button", "kd-btn" + (ghost ? " ghost" : ""), label);
    b.type = "button";
    b.addEventListener("click", onClick);
    return b;
  }

  function cartPanelBody() {
    var wrap = el("div");
    function draw() {
      wrap.innerHTML = "";
      var names = Object.keys(cart);
      if (!names.length) {
        wrap.appendChild(el("p", "kd-muted", "Your bag is empty. Add a piece from the collection to begin."));
        wrap.appendChild(button("Browse the collection", function () { window.location.href = CATALOG; }));
        return;
      }
      var total = 0;
      names.forEach(function (name) {
        var line = cart[name];
        total += line.qty * line.price;
        var row = el("div", "kd-row");
        var info = el("div", "kd-grow");
        info.append(el("strong", null, name), el("p", "kd-muted", money(line.price) + " each"));
        var qty = el("div", "kd-qty");
        var minus = el("button", null, "−");
        minus.addEventListener("click", function () { changeQty(name, -1); draw(); });
        var count = el("span", null, String(line.qty));
        count.style.margin = "0 .4rem";
        var plus = el("button", null, "+");
        plus.addEventListener("click", function () { changeQty(name, 1); draw(); });
        qty.append(minus, count, plus);
        var remove = el("button", "kd-link", "Remove");
        remove.style.background = "none";
        remove.style.border = "0";
        remove.style.cursor = "pointer";
        remove.addEventListener("click", function () { removeLine(name); draw(); });
        row.append(info, qty, remove);
        wrap.appendChild(row);
      });
      var totalRow = el("p", null, "Subtotal: " + money(total));
      totalRow.style.fontWeight = "600";
      wrap.appendChild(totalRow);
      wrap.appendChild(button("Checkout", function () {
        toast("Checkout is a demo. Connect a payment provider to take orders.");
      }));
    }
    draw();
    return wrap;
  }

  function wishlistPanelBody() {
    var wrap = el("div");
    function draw() {
      wrap.innerHTML = "";
      if (!wishlist.length) {
        wrap.appendChild(el("p", "kd-muted", "Nothing saved yet. Tap the heart on any piece to keep it here."));
        return;
      }
      wishlist.forEach(function (name) {
        var row = el("div", "kd-row");
        var info = el("div", "kd-grow");
        var link = el("a", "kd-link", name);
        link.href = PRODUCT;
        info.appendChild(link);
        var remove = el("button", "kd-link", "Remove");
        remove.style.background = "none";
        remove.style.border = "0";
        remove.style.cursor = "pointer";
        remove.addEventListener("click", function () { toggleWish(name); draw(); });
        row.append(info, remove);
        wrap.appendChild(row);
      });
    }
    draw();
    return wrap;
  }

  function searchPanelBody() {
    var wrap = el("div");
    var input = el("input", "kd-input");
    input.type = "search";
    input.placeholder = "Search by name, fabric or weave";
    var results = el("div");
    var names = [];
    $$(".group").forEach(function (card) {
      var t = card.querySelector("h3, h4");
      if (t) names.push(clean(t.textContent));
    });
    function go(term) {
      if (!term) return;
      window.location.href = CATALOG + "?q=" + encodeURIComponent(term);
    }
    function draw() {
      results.innerHTML = "";
      var q = input.value.trim().toLowerCase();
      if (!q) return;
      names.filter(function (n) { return n.toLowerCase().indexOf(q) !== -1; }).slice(0, 6).forEach(function (n) {
        var link = el("a", "kd-result kd-link", n);
        link.href = PRODUCT;
        results.appendChild(link);
      });
      var all = button('Search the collection for "' + input.value.trim() + '"', function () { go(input.value.trim()); });
      results.appendChild(all);
    }
    input.addEventListener("input", draw);
    input.addEventListener("keydown", function (e) { if (e.key === "Enter") go(input.value.trim()); });
    wrap.append(input, results);
    setTimeout(function () { input.focus(); }, 60);
    return wrap;
  }

  function conciergeBody(title) {
    var wrap = el("form");
    wrap.noValidate = false;
    wrap.append(
      el("p", "kd-muted", "Speak with a KADHA concierge on " + PHONE + " or leave your details and we will reach out."),
      el("p", "kd-muted", "Request: " + title)
    );
    ["Your name", "Email or phone"].forEach(function (ph) {
      var i = el("input", "kd-input");
      i.placeholder = ph;
      i.required = true;
      wrap.appendChild(i);
    });
    var note = el("textarea", "kd-input");
    note.rows = 4;
    note.placeholder = "Tell us about the occasion or the drape you have in mind";
    wrap.appendChild(note);
    var submit = el("button", "kd-btn", "Send request");
    submit.type = "submit";
    wrap.appendChild(submit);
    wrap.addEventListener("submit", function (e) {
      e.preventDefault();
      closePanel();
      toast("Thank you. A concierge will reach out shortly.");
    });
    return wrap;
  }

  // ---------- catalog filters ----------
  var FABRICS = ["Mul", "Jamdani", "Dhaniakhali", "Tussar", "Chanderi", "Santipur"];
  var COLOURS = { "Kora Natural Ivory": ["Kora", "Ivory"], "Crimson Madder": ["Crimson", "Madder"], "Haldi Mustard": ["Haldi", "Mustard"], "Indigo Night": ["Indigo"], "Sage & Moss": ["Sage", "Moss"] };
  var OCCASIONS = { "Summer Morning Ceremonies": ["Summer", "Ceremon"], "Heirloom Trousseau / Bridal": ["Heirloom", "Trousseau", "Bridal"], "Everyday Breathable Mul": ["Everyday", "Breathable"] };
  var PRICE_BRACKETS = [[0, 7500], [7500, 15000], [15000, Infinity]];

  var state = { fabrics: {}, price: null, colour: null, occasion: null, query: "", page: 1 };

  function gridCards() {
    var cards = $$(".group").filter(function (c) { return c.querySelector("h3, h4"); });
    if (!cards.length) return [];
    return cards.filter(function (c) { return c.parentElement === cards[0].parentElement; });
  }
  function cardPrice(card) {
    var m = (card.textContent || "").match(/₹\s?([\d,]+)/);
    return m ? Number(m[1].replace(/,/g, "")) : null;
  }
  function matchesAny(text, words) {
    var t = text.toLowerCase();
    return words.some(function (w) { return t.indexOf(w.toLowerCase()) !== -1; });
  }

  function applyCatalogFilters() {
    if (!IS_CATALOG) return;
    var cards = gridCards();
    var fabrics = Object.keys(state.fabrics).filter(function (f) { return state.fabrics[f]; });
    var visible = cards.filter(function (card) {
      var text = card.textContent || "";
      if (fabrics.length && !matchesAny(text, fabrics)) return false;
      if (state.price !== null) {
        var p = cardPrice(card);
        var b = PRICE_BRACKETS[state.price];
        if (p !== null && (p < b[0] || p >= b[1])) return false;
      }
      if (state.colour && !matchesAny(text, COLOURS[state.colour])) return false;
      if (state.occasion && !matchesAny(text, OCCASIONS[state.occasion])) return false;
      if (state.query && text.toLowerCase().indexOf(state.query.toLowerCase()) === -1) return false;
      return true;
    });
    cards.forEach(function (card) { card.style.display = "none"; });
    var pageSize = 6;
    var pages = Math.max(1, Math.ceil(visible.length / pageSize));
    if (state.page > pages) state.page = pages;
    visible.forEach(function (card, i) {
      var p = Math.floor(i / pageSize) + 1;
      card.style.display = p === state.page ? "" : "none";
    });
    renderPager(pages, visible.length);
    var heading = $("h1");
    if (heading && state.query) heading.textContent = "Results for “" + state.query + "”";
  }

  function renderPager(pages, count) {
    var prev = $$("button").filter(function (b) { return clean(b.textContent) === "chevron_left"; })[0];
    if (!prev) return;
    var next = $$("button").filter(function (b) { return clean(b.textContent) === "chevron_right"; })[0];
    var numbers = $$("button").filter(function (b) { return /^\d+$/.test(clean(b.textContent)); });
    numbers.forEach(function (b, i) {
      var n = i + 1;
      b.style.display = n <= pages ? "" : "none";
      b.textContent = String(n);
      b.classList.toggle("kd-active", n === state.page);
    });
    prev.disabled = state.page <= 1;
    next.disabled = state.page >= pages;
    if (!prev.dataset.wired) {
      prev.dataset.wired = "1";
      prev.addEventListener("click", function () { state.page--; applyCatalogFilters(); });
      next.dataset.wired = "1";
      next.addEventListener("click", function () { state.page++; applyCatalogFilters(); });
      numbers.forEach(function (b, i) {
        b.addEventListener("click", function () { state.page = i + 1; applyCatalogFilters(); });
      });
    }
    var summary = $$("p, span").filter(function (n) { return /Showing/i.test(n.textContent) && n.children.length === 0; })[0];
    if (summary) summary.textContent = "Showing " + count + " pieces";
  }

  function fabricOfCheckbox(input) {
    var label = input.closest("label") || input.parentElement;
    var text = clean(label ? label.textContent : "");
    for (var i = 0; i < FABRICS.length; i++) {
      if (text.indexOf(FABRICS[i]) !== -1) return FABRICS[i];
    }
    return null;
  }

  function wireCatalogFilters() {
    // Fabric checkboxes: sidebar and drawer copies stay in sync.
    $$("input[type=checkbox]").forEach(function (input) {
      var fab = fabricOfCheckbox(input);
      if (!fab) return;
      input.addEventListener("change", function () {
        state.fabrics[fab] = input.checked;
        $$("input[type=checkbox]").forEach(function (other) {
          if (other !== input && fabricOfCheckbox(other) === fab) other.checked = input.checked;
        });
        state.page = 1;
        applyCatalogFilters();
      });
    });
    // Price radios.
    var priceRadios = $$("input[name='mobile_price']");
    priceRadios.forEach(function (r, i) {
      r.addEventListener("change", function () { state.price = i; state.page = 1; applyCatalogFilters(); });
    });
    // Occasion radios.
    var occRadios = $$("input[name='occasion']");
    occRadios.forEach(function (r) {
      r.addEventListener("change", function () {
        var label = clean((r.closest("label") || r.parentElement).textContent);
        var key = Object.keys(OCCASIONS).filter(function (k) { return label.indexOf(k.split(" ")[0]) !== -1; })[0];
        state.occasion = key || null;
        state.page = 1;
        applyCatalogFilters();
      });
    });
  }

  function showFilterDrawer(show) {
    var drawer = document.getElementById("filterDrawer");
    if (!drawer) return;
    if (show) {
      drawer.classList.remove("hidden", "translate-x-full");
      drawer.classList.add("translate-x-0");
    } else {
      drawer.classList.remove("translate-x-0");
      drawer.classList.add("translate-x-full", "hidden");
    }
  }

  function clearCatalogFilters() {
    state.fabrics = {};
    state.price = null;
    state.colour = null;
    state.occasion = null;
    state.query = "";
    state.page = 1;
    $$("input[type=checkbox]").forEach(function (c) { if (fabricOfCheckbox(c)) c.checked = false; });
    $$("input[name='mobile_price'], input[name='occasion']").forEach(function (r) { r.checked = false; });
    $$(".kd-active-colour").forEach(function (b) { b.classList.remove("kd-active", "kd-active-colour"); });
    var heading = $("h1");
    if (heading && heading.dataset.original) heading.textContent = heading.dataset.original;
    applyCatalogFilters();
  }

  // ---------- lightbox ----------
  function openLightbox() {
    var src = document.getElementById("mainDrapeViewer");
    if (!src) return;
    var box = el("div", "kd-lightbox");
    var img = el("img");
    img.src = src.getAttribute("src");
    img.alt = src.getAttribute("alt") || "Drape detail";
    box.appendChild(img);
    box.addEventListener("click", function () { box.remove(); });
    document.body.appendChild(box);
  }
  function closeLightbox() {
    $$(".kd-lightbox").forEach(function (n) { n.remove(); });
  }

  // ---------- wire every button ----------
  function wireButtons() {
    $$("button").forEach(function (btn) {
      var label = clean(btn.getAttribute("aria-label") || "");
      var text = clean(btn.textContent);
      var inHeader = !!btn.closest("header");

      if (inHeader && label === "Shopping bag") {
        btn.addEventListener("click", function () { openPanel("Your bag", function () { return window.KADHA_BAG ? window.KADHA_BAG() : cartPanelBody(); }); });
        return;
      }
      if (inHeader && label === "Wishlist") {
        btn.addEventListener("click", function () { openPanel("Your wishlist", wishlistPanelBody); });
        return;
      }
      if (inHeader && /search/i.test(label)) {
        btn.addEventListener("click", function () { openPanel("Search", searchPanelBody); });
        return;
      }
      if (/add to wishlist|save to vault/i.test(label)) {
        var name = nameOf(btn);
        setHeart(btn, wishlist.indexOf(name) !== -1);
        btn.addEventListener("click", function () { setHeart(btn, toggleWish(name)); });
        return;
      }
      if (/magnify/i.test(label)) {
        btn.addEventListener("click", openLightbox);
        return;
      }
      if (/quick drape view/i.test(text)) {
        btn.addEventListener("click", function () { window.location.href = PRODUCT; });
        return;
      }
      if (/Acquire|Add to Set|Add to Handcrafted Bag|Add to Bag|Add to Cart/i.test(text)) {
        btn.addEventListener("click", function () { addToCart(nameOf(btn), priceOf(btn), idOf(btn)); });
        return;
      }
      if (/Request Tactile Box|Video Drape Call|Book Loom Visit/i.test(text)) {
        btn.addEventListener("click", function () {
          openPanel("Concierge", function () { return conciergeBody(text); });
        });
        return;
      }
      if (text === "Check") {
        btn.addEventListener("click", function () {
          var input = btn.parentElement && btn.parentElement.querySelector("input");
          var pin = input ? input.value.trim() : "";
          if (/^\d{6}$/.test(pin)) {
            if (window.KADHA_PIN) { window.KADHA_PIN(pin, btn); } else { toast("PIN " + pin + " saved."); }
          } else {
            toast("Please enter a 6-digit PIN.");
          }
        });
        return;
      }
      if (/^(Join|Request Invite|Subscribe)$/i.test(text)) {
        btn.addEventListener("click", function (e) {
          var container = btn.closest("form") || btn.parentElement;
          var input = container && container.querySelector("input[type=email]");
          if (!input || !input.value.trim() || !input.checkValidity()) {
            toast("Please enter a valid email address.");
            if (input) input.focus();
            e.preventDefault();
            return;
          }
          input.value = "";
          toast("You're on the list. Thank you for joining KADHA.");
          e.preventDefault();
        });
        return;
      }
      if (IS_CATALOG && /^Clear all$/i.test(text)) {
        btn.addEventListener("click", clearCatalogFilters);
        return;
      }
      if (IS_CATALOG && /Apply Filters/i.test(text)) {
        btn.addEventListener("click", function () { showFilterDrawer(false); applyCatalogFilters(); toast("Filters applied"); });
        return;
      }
      if (IS_CATALOG && btn.id === "toggleFilterBtn") {
        btn.addEventListener("click", function () { showFilterDrawer(true); });
        return;
      }
      if (IS_CATALOG && btn.id === "closeFilterBtn") {
        btn.addEventListener("click", function () { showFilterDrawer(false); });
        return;
      }
      if (IS_CATALOG && btn.title && COLOURS[btn.title]) {
        btn.addEventListener("click", function () {
          var same = state.colour === btn.title;
          $$(".kd-active-colour").forEach(function (b) { b.classList.remove("kd-active", "kd-active-colour"); });
          state.colour = same ? null : btn.title;
          if (!same) { btn.classList.add("kd-active", "kd-active-colour"); }
          state.page = 1;
          applyCatalogFilters();
        });
        return;
      }
      if (IS_HOME && /^(All|Santipur|Chanderi)(\s*\(\d+\))?$/.test(text)) {
        btn.addEventListener("click", function () {
          var keyword = text.indexOf("Santipur") === 0 ? "Santipur" : text.indexOf("Chanderi") === 0 ? "Chanderi" : null;
          Array.prototype.slice.call(btn.parentElement.children).forEach(function (c) {
            c.classList.toggle("kd-active", c === btn);
          });
          gridCards().forEach(function (card) {
            card.style.display = !keyword || (card.textContent || "").indexOf(keyword) !== -1 ? "" : "none";
          });
          $$(".group").forEach(function (card) {
            if (!card.querySelector("h3, h4") || gridCards().indexOf(card) !== -1) return;
            card.style.display = !keyword || (card.textContent || "").indexOf(keyword) !== -1 ? "" : "none";
          });
        });
        return;
      }
      if (/Filters/i.test(text) && !IS_CATALOG) {
        btn.addEventListener("click", function () { window.location.href = CATALOG; });
      }
    });

    // Concierge link in the header.
    $$("a[data-path='drape-consultation']").forEach(function (a) {
      a.addEventListener("click", function (e) {
        e.preventDefault();
        openPanel("Concierge", function () { return conciergeBody("Concierge request"); });
      });
    });
  }

  // ---------- design cards open their page ----------
  function linkCards() {
    var FAB = ["Mul", "Jamdani", "Dhaniakhali", "Tussar", "Chanderi", "Santipur", "Silk", "Cotton", "Linen", "Brocade"];
    $$(".group").forEach(function (card) {
      var title = card.querySelector("h3, h4");
      if (!title || card.dataset.linked) return;
      card.dataset.linked = "1";
      if (IS_HOME && title.tagName === "H3") {
        var t = title.textContent.toLowerCase();
        for (var i = 0; i < FAB.length; i++) {
          if (t.indexOf(FAB[i].toLowerCase()) !== -1) {
            card.dataset.target = CATALOG + "?fabric=" + encodeURIComponent(FAB[i]);
            break;
          }
        }
      }
      card.style.cursor = "pointer";
      card.addEventListener("click", function (e) {
        if (e.target.closest("button, a, input, select, label")) return;
        window.location.href = card.dataset.target || (IS_CATALOG ? PRODUCT : PRODUCT);
      });
    });
  }

  // ---------- query and fabric links from other pages ----------
  function readParams() {
    var params = new URLSearchParams(window.location.search);
    if (!IS_CATALOG) return;
    var heading = $("h1");
    if (heading) heading.dataset.original = heading.textContent;
    var fabric = params.get("fabric");
    if (fabric) state.fabrics[fabric] = true;
    var q = params.get("q");
    if (q) state.query = q;
    if (fabric || q) {
      var label = fabric ? fabric + " weaves" : "Results for “" + q + "”";
      if (heading) heading.textContent = label;
    }
    // Make the matching fabric checkboxes show as checked.
    $$("input[type=checkbox]").forEach(function (c) {
      var fab = fabricOfCheckbox(c);
      if (fab && state.fabrics[fab]) c.checked = true;
    });
  }

  function wireFabricLinks() {
    $$("a[href='#'], a[href='collections.html']").forEach(function (a) {
      var text = clean(a.textContent);
      for (var i = 0; i < FABRICS.length; i++) {
        if (text.indexOf(FABRICS[i]) !== -1 && text.length < 40 && !a.closest(".group")) {
          a.href = CATALOG + "?fabric=" + encodeURIComponent(FABRICS[i]);
          break;
        }
      }
    });
  }

  // ---------- mobile menu ----------
  function wireMobileMenu() {
    var actions = $("header > div:nth-of-type(2) > div:nth-of-type(2)");
    var nav = $("header > div:nth-of-type(2) > nav");
    if (!actions || !nav) return;
    var burger = el("button", "kd-burger", "☰");
    burger.type = "button";
    burger.setAttribute("aria-label", "Open menu");
    burger.style.cssText = "background:none;border:0;font-size:1.5rem;cursor:pointer;color:#541424;padding:0 .25rem;";
    burger.addEventListener("click", function () {
      openPanel("Menu", function () {
        var list = el("div");
        Array.prototype.slice.call(nav.querySelectorAll("a")).forEach(function (a) {
          var link = el("a", "kd-result kd-link", clean(a.textContent));
          link.href = a.getAttribute("href");
          list.appendChild(link);
        });
        return list;
      });
    });
    actions.insertBefore(burger, actions.firstChild);
    var style = el("style");
    style.textContent = "@media (min-width:1024px){.kd-burger{display:none!important}}";
    document.head.appendChild(style);
  }

  // ---------- catalog sorting ----------
  function wireSort() {
    if (!IS_CATALOG) return;
    var sel = $$("select")[0];
    if (!sel) return;
    var cards = gridCards();
    cards.forEach(function (c, i) { c.dataset.idx = String(i); });
    sel.addEventListener("change", function () {
      var label = (sel.options[sel.selectedIndex] || {}).text || "";
      label = label.toLowerCase();
      var list = gridCards();
      if (!list.length) return;
      var parent = list[0].parentElement;
      var sorted = list.slice();
      if (/low/.test(label)) sorted.sort(function (a, b) { return (cardPrice(a) || 0) - (cardPrice(b) || 0); });
      else if (/high/.test(label)) sorted.sort(function (a, b) { return (cardPrice(b) || 0) - (cardPrice(a) || 0); });
      else if (/name/.test(label)) sorted.sort(function (a, b) {
        var na = clean(a.querySelector("h3, h4").textContent), nb = clean(b.querySelector("h3, h4").textContent);
        return na.localeCompare(nb);
      });
      else sorted.sort(function (a, b) { return Number(a.dataset.idx) - Number(b.dataset.idx); });
      sorted.forEach(function (c) { parent.appendChild(c); });
      state.page = 1;
      applyCatalogFilters();
    });
  }

  // ---------- SEO ----------
  function setSeo() {
    var meta = {
      "index.html": ["KADHA | The Vasthra Edit: handloom sarees", "Handloom sarees chosen for drape, colour and craft. Shop silk, cotton, linen and festive weaves from KADHA, The Vasthra Edit."],
      "collections.html": ["Collections and weaves | KADHA", "Browse KADHA's collections of handloom sarees by weave, fabric, colour and occasion."],
      "product.html": ["Saree details | KADHA", "Fabric, weave and care details for this KADHA saree."]
    };
    var entry = meta[PAGE];
    if (!entry) return;
    document.title = entry[0];
    var desc = document.querySelector("meta[name='description']");
    if (!desc) {
      desc = el("meta");
      desc.name = "description";
      document.head.appendChild(desc);
    }
    desc.content = entry[1];
  }

  // ---------- server data ----------
  var apiProducts = [];
  var currentId = new URLSearchParams(window.location.search).get("id");

  function fetchJSON(url, opts) {
    return fetch(url, opts).then(function (r) {
      return r.json().then(function (d) {
        if (!r.ok) throw new Error(d.error || "Request failed");
        return d;
      });
    });
  }

  function idOf(node) {
    var c = node.closest("[data-id]");
    if (c && c.dataset.id) return c.dataset.id;
    if (IS_PRODUCT && currentId) return currentId;
    var n = nameOf(node);
    var hit = apiProducts.filter(function (p) { return p.name === n; })[0];
    return hit ? hit.id : null;
  }

  function leafWithRupee(root) {
    var nodes = root.querySelectorAll("*");
    for (var i = 0; i < nodes.length; i++) {
      if (nodes[i].children.length === 0 && /₹/.test(nodes[i].textContent)) return nodes[i];
    }
    return null;
  }

  function stockNote(stock) {
    if (stock <= 0) return "Sold out";
    if (stock <= 2) return "Only " + stock + " left";
    return "";
  }

  // Catalogue: rebuild the grid from the server, reusing the design's card.
  function renderCatalogue() {
    var cards = gridCards();
    if (!cards.length || !apiProducts.length) return;
    var parent = cards[0].parentElement;
    var template = cards[0].cloneNode(true);
    cards.forEach(function (c) { c.remove(); });
    apiProducts.forEach(function (p) {
      var card = template.cloneNode(true);
      card.dataset.id = p.id;
      card.dataset.linked = "";
      card.dataset.target = PRODUCT + "?id=" + encodeURIComponent(p.id);
      card.style.display = "";
      var title = card.querySelector("h3, h4");
      if (title) title.textContent = p.name;
      var desc = card.querySelector("p");
      if (desc) desc.textContent = p.description;
      var img = card.querySelector("img");
      var src = p.image || (p.photos && p.photos[0]);
      if (img && src) { img.src = src; img.alt = p.name; }
      var price = leafWithRupee(card);
      if (price) price.textContent = money(p.price);
      var note = stockNote(p.stock);
      if (note && title) {
        var badge = el("p", "kd-muted", note);
        badge.style.cssText = "font-size:12px;letter-spacing:.08em;text-transform:uppercase;margin:0 0 .4rem;";
        title.insertAdjacentElement("beforebegin", badge);
      }
      Array.prototype.slice.call(card.querySelectorAll("button")).forEach(function (b) {
        if (/acquire/i.test(b.textContent) && p.stock <= 0) { b.disabled = true; b.textContent = "Sold out"; }
      });
      parent.appendChild(card);
    });
  }

  // Product page: fill the design with the piece from the server.
  function fillProduct() {
    if (!IS_PRODUCT || !currentId) return;
    var p = apiProducts.filter(function (x) { return x.id === currentId; })[0];
    if (!p) return;
    document.title = p.name + " | KADHA";
    var h1 = $("h1");
    if (h1) h1.textContent = p.name;
    var paras = $$("p").filter(function (x) { return x.textContent.trim().length > 60 && !x.closest("footer"); });
    if (paras[0]) paras[0].textContent = p.description;
    var price = leafWithRupee($("main") || document.body);
    if (price) price.textContent = money(p.price);
    var viewer = document.getElementById("mainDrapeViewer");
    if (viewer && p.image) { viewer.src = p.image; viewer.alt = p.name; }
    var bagBtn = $$("button").filter(function (b) { return /Handcrafted Bag/i.test(b.textContent); })[0];
    if (bagBtn) {
      var walker = document.createTreeWalker(bagBtn, NodeFilter.SHOW_TEXT);
      var t;
      while ((t = walker.nextNode())) {
        if (/₹/.test(t.nodeValue)) { t.nodeValue = t.nodeValue.replace(/₹\s?[\d,]+/, money(p.price)); break; }
      }
      if (p.stock <= 0) { bagBtn.disabled = true; bagBtn.textContent = "Sold out"; }
    }
    var note = stockNote(p.stock);
    if (note && h1) {
      var badge = el("p", "kd-muted", note);
      badge.style.cssText = "font-size:12px;letter-spacing:.08em;text-transform:uppercase;";
      h1.insertAdjacentElement("afterend", badge);
    }
  }

  // ---------- init ----------
  function start() {
    setSeo();
    renderCatalogue();
    fillProduct();
    wireMobileMenu();
    wireSort();
    fixHeaderLayout();
    scrollTopBar();
    wireButtons();
    linkCards();
    readParams();
    wireFabricLinks();
    wireCatalogFilters();
    applyCatalogFilters();
    updateCounts();
    if (window.KADHA_READY) window.KADHA_READY();
  }

  // Shared helpers for the store script (store.js).
  window.KADHA = {
    $: $, $$: $$, el: el, esc: esc, money: money, clean: clean,
    openPanel: openPanel, closePanel: closePanel, toast: toast,
    fetchJSON: fetchJSON, button: button,
    getCart: function () { return cart; },
    saveCart: function () { write(CART_KEY, cart); updateCounts(); },
    clearCart: function () { cart = {}; write(CART_KEY, cart); updateCounts(); },
    products: function () { return apiProducts; },
    currentId: function () { return currentId; },
    PRODUCT: PRODUCT, CATALOG: CATALOG
  };

  document.addEventListener("keydown", function (e) {
    if (e.key === "Escape") { closePanel(); closeLightbox(); showFilterDrawer(false); }
  });

  // Load the catalogue from the server; if the server is not running, the design's static cards stay.
  fetchJSON("/api/products")
    .then(function (list) { apiProducts = list; })
    .catch(function () { apiProducts = []; })
    .then(start);
})();
