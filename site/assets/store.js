/* KADHA store features that talk to the server (server.js):
   bag and checkout, coupons, gift wrap, PIN delivery check, accounts, order tracking,
   reviews, recently viewed, "you may also like", and the festive sale countdown.
   Payments are on hold: checkout places an order and nothing is charged. */
(function () {
  "use strict";
  var K = window.KADHA;
  if (!K) return;
  var $ = K.$, $$ = K.$$, el = K.el, money = K.money, toast = K.toast, openPanel = K.openPanel, fetchJSON = K.fetchJSON;

  var TOKEN_KEY = "kd-token";
  var RECENT_KEY = "kd-recent";
  var settings = { sale: { title: "", endsAt: "" }, giftWrapPrice: 0 };
  var bag = { coupon: null, percent: 0, giftWrap: false };
  var me = null;

  function token() { return localStorage.getItem(TOKEN_KEY) || ""; }
  function authed(opts) {
    opts = opts || {};
    opts.headers = Object.assign({ "Content-Type": "application/json" }, token() ? { Authorization: "Bearer " + token() } : {});
    return opts;
  }
  function post(url, body) { return fetchJSON(url, authed({ method: "POST", body: JSON.stringify(body) })); }
  function put(url, body) { return fetchJSON(url, authed({ method: "PUT", body: JSON.stringify(body) })); }
  function btn(label, fn, ghost) { return K.button(label, fn, ghost); }
  function para(text, muted) { var p = el("p", muted ? "kd-muted" : null, text); return p; }
  function field(placeholder, type, value) {
    var i = el("input", "kd-input");
    i.placeholder = placeholder;
    i.type = type || "text";
    if (value) i.value = value;
    return i;
  }
  function redrawBag() { openPanel("Your bag", bagBody); }

  // ---------- settings and sale countdown ----------
  function loadSettings() {
    return fetchJSON("/api/settings").then(function (s) { settings = s; }).catch(function () {});
  }
  function countdown() {
    var end = settings.sale && settings.sale.endsAt ? new Date(settings.sale.endsAt) : null;
    if (!end || isNaN(end) || end <= new Date()) return null;
    var ms = end - new Date();
    var d = Math.floor(ms / 864e5), h = Math.floor(ms % 864e5 / 36e5), m = Math.floor(ms % 36e5 / 6e4);
    return (d ? d + "d " : "") + h + "h " + m + "m";
  }
  function showSaleBanner() {
    var banner = el("div", "kd-sale");
    banner.style.cssText = "background:#541424;color:#FFFDF9;text-align:center;font-size:13px;padding:.55rem 1rem;letter-spacing:.06em;";
    var header = $("header");
    if (!header) return;
    header.insertAdjacentElement("afterend", banner);
    function tick() {
      var left = countdown();
      if (!left) { banner.remove(); return; }
      banner.textContent = (settings.sale.title || "Festive sale") + " · ends in " + left;
    }
    tick();
    setInterval(tick, 30000);
  }

  // ---------- bag ----------
  function bagTotals() {
    var total = 0;
    var cart = K.getCart();
    Object.keys(cart).forEach(function (k) { total += cart[k].qty * cart[k].price; });
    var discount = bag.coupon ? Math.round(total * bag.percent / 100) : 0;
    var wrap = bag.giftWrap ? Number(settings.giftWrapPrice) || 0 : 0;
    return { subtotal: total, discount: discount, wrap: wrap, grand: total - discount + wrap };
  }

  function bagBody() {
    var wrap = el("div");
    var cart = K.getCart();
    var names = Object.keys(cart);
    if (!names.length) {
      wrap.append(para("Your bag is empty. Add a piece from the collection to begin.", true));
      wrap.append(btn("Browse the collection", function () { window.location.href = K.CATALOG; }));
      wrap.append(btn("Track an order", function () { openPanel("Track an order", trackBody); }, true));
      wrap.append(btn(me ? "My account" : "Sign in", function () { openPanel("Account", accountBody); }, true));
      return wrap;
    }
    names.forEach(function (name) {
      var line = cart[name];
      var row = el("div", "kd-row");
      var info = el("div", "kd-grow");
      info.append(el("strong", null, name), para(money(line.price) + " each", true));
      var q = el("div", "kd-qty");
      var minus = el("button", null, "−");
      minus.addEventListener("click", function () { changeQty(name, -1); });
      var count = el("span", null, String(line.qty));
      count.style.margin = "0 .4rem";
      var plus = el("button", null, "+");
      plus.addEventListener("click", function () { changeQty(name, 1); });
      q.append(minus, count, plus);
      var remove = el("button", "kd-link", "Remove");
      remove.style.cssText = "background:none;border:0;cursor:pointer;";
      remove.addEventListener("click", function () { delete cart[name]; K.saveCart(); redrawBag(); });
      row.append(info, q, remove);
      wrap.appendChild(row);
    });

    // Coupon
    var couponRow = el("div", "kd-row");
    var code = field("Coupon code");
    if (bag.coupon) code.value = bag.coupon;
    var apply = el("button", "kd-link", "Apply");
    apply.style.cssText = "background:none;border:0;cursor:pointer;";
    apply.addEventListener("click", function () {
      post("/api/coupons/check", { code: code.value }).then(function (res) {
        if (res.valid) { bag.coupon = res.code; bag.percent = res.percent; toast(res.percent + "% off applied"); }
        else { bag.coupon = null; bag.percent = 0; toast("That code is not valid."); }
        redrawBag();
      }).catch(function () { toast("Could not check the code. Please try again."); });
    });
    couponRow.append(code, apply);
    wrap.appendChild(couponRow);

    // Gift wrap
    if (Number(settings.giftWrapPrice) > 0) {
      var label = el("label", "kd-muted");
      var box = el("input");
      box.type = "checkbox";
      box.checked = bag.giftWrap;
      box.addEventListener("change", function () { bag.giftWrap = box.checked; redrawBag(); });
      label.append(box, " Add gift wrap (" + money(settings.giftWrapPrice) + ")");
      wrap.appendChild(label);
    }

    var t = bagTotals();
    var summary = el("div", "kd-muted");
    summary.innerHTML = "Subtotal: " + money(t.subtotal) +
      (t.discount ? "<br>Coupon " + K.esc(bag.coupon) + ": −" + money(t.discount) : "") +
      (t.wrap ? "<br>Gift wrap: " + money(t.wrap) : "") +
      "<br>Delivery is calculated at checkout." +
      "<br><strong>Total: " + money(t.grand) + "</strong>";
    wrap.appendChild(summary);
    wrap.appendChild(btn("Checkout", function () { openPanel("Checkout", checkoutBody); }));
    wrap.appendChild(btn("Track an order", function () { openPanel("Track an order", trackBody); }, true));
    return wrap;
  }

  function changeQty(name, delta) {
    var cart = K.getCart();
    if (!cart[name]) return;
    cart[name].qty += delta;
    if (cart[name].qty <= 0) delete cart[name];
    K.saveCart();
    redrawBag();
  }

  // ---------- PIN delivery check (product page) ----------
  function pinCheck(pin) {
    fetchJSON("/api/delivery?pin=" + encodeURIComponent(pin))
      .then(function (d) {
        toast("Delivery: " + d.days + (d.fee ? " · " + money(d.fee) + " shipping" : " · no delivery charge"));
      })
      .catch(function (e) { toast(e.message); });
  }

  // ---------- checkout ----------
  function checkoutBody() {
    var wrap = el("form");
    var addr = me && me.addresses && me.addresses[0] ? me.addresses[0] : {};
    var name = field("Full name", "text", addr.name || (me ? me.name : ""));
    var email = field("Email", "email", me ? me.email : "");
    var phone = field("Phone", "tel", addr.phone || "");
    var line = el("textarea", "kd-input");
    line.placeholder = "Delivery address";
    line.value = addr.line || "";
    var pin = field("6-digit PIN code", "text", addr.pin || "");
    pin.maxLength = 6;
    var estimate = para("", true);
    pin.addEventListener("change", function () {
      if (/^\d{6}$/.test(pin.value)) {
        fetchJSON("/api/delivery?pin=" + pin.value).then(function (d) {
          estimate.textContent = "Delivery: " + d.days + (d.fee ? " · " + money(d.fee) + " shipping" : " · no delivery charge");
        });
      }
    });
    var note = para("Payment is on hold. We will contact you to complete payment before dispatch.", true);
    var submit = el("button", "kd-btn", "Place order");
    submit.type = "submit";
    wrap.append(name, email, phone, line, pin, estimate, note, submit);
    wrap.addEventListener("submit", function (e) {
      e.preventDefault();
      var cart = K.getCart();
      var items = Object.keys(cart).map(function (k) {
        return { id: cart[k].id, qty: cart[k].qty };
      });
      if (items.some(function (i) { return !i.id; })) {
        toast("Some pieces could not be matched. Please remove and add them again.");
        return;
      }
      submit.disabled = true;
      post("/api/orders", {
        items: items,
        customer: { name: name.value, email: email.value, phone: phone.value, line: line.value, pin: pin.value },
        coupon: bag.coupon || "",
        giftWrap: bag.giftWrap
      }).then(function (res) {
        K.clearCart();
        bag = { coupon: null, percent: 0, giftWrap: false };
        openPanel("Order received", function () {
          var box = el("div");
          box.append(
            para("Thank you. Your order number is " + res.order.number + "."),
            para(res.message, true),
            para("Total: " + money(res.order.total)),
            btn("Track this order", function () { openPanel("Track an order", trackBody); })
          );
          return box;
        });
      }).catch(function (err) {
        submit.disabled = false;
        toast(err.message);
      });
    });
    return wrap;
  }

  // ---------- order tracking ----------
  function trackBody() {
    var wrap = el("form");
    var number = field("Order number, e.g. KD-100001");
    var email = field("Email used at checkout", "email");
    var result = el("div");
    var go = el("button", "kd-btn", "Track");
    go.type = "submit";
    wrap.append(number, email, go, result);
    wrap.addEventListener("submit", function (e) {
      e.preventDefault();
      fetchJSON("/api/orders/track?number=" + encodeURIComponent(number.value) + "&email=" + encodeURIComponent(email.value))
        .then(function (o) {
          result.innerHTML = "";
          result.append(para(o.number + " · " + o.statusLabel, false));
          o.timeline.forEach(function (t) {
            result.append(para(new Date(t.at).toLocaleString("en-IN") + " — " + t.status.replace(/_/g, " "), true));
          });
        })
        .catch(function (err) { result.innerHTML = ""; result.append(para(err.message, true)); });
    });
    return wrap;
  }

  // ---------- accounts ----------
  function accountBody() {
    if (!token() || !me) return loginBody();
    var wrap = el("div");
    wrap.append(para("Signed in as " + me.name + " (" + me.email + ")"));
    wrap.append(el("h3", null, "Saved address"));
    var box = el("textarea", "kd-input");
    box.rows = 4;
    box.placeholder = "One address per line: name | phone | address | PIN";
    box.value = (me.addresses || []).map(function (a) { return [a.name, a.phone, a.line, a.pin].join(" | "); }).join("\n");
    var save = btn("Save address", function () {
      var addresses = box.value.split("\n").map(function (l) {
        var p = l.split("|").map(function (x) { return x.trim(); });
        return { name: p[0] || "", phone: p[1] || "", line: p[2] || "", pin: p[3] || "" };
      }).filter(function (a) { return a.line; });
      put("/api/me/addresses", { addresses: addresses }).then(function (u) { me = u; toast("Address saved."); }).catch(function (e) { toast(e.message); });
    });
    wrap.append(box, save);
    wrap.append(el("h3", null, "Your orders"));
    var list = el("div");
    wrap.append(list);
    fetchJSON("/api/me/orders", authed()).then(function (orders) {
      if (!orders.length) list.append(para("No orders yet.", true));
      orders.forEach(function (o) { list.append(para(o.number + " · " + o.statusLabel + " · " + money(o.total), false)); });
    }).catch(function () {});
    wrap.append(btn("Sign out", function () {
      post("/api/auth/logout", {}).catch(function () {});
      localStorage.removeItem(TOKEN_KEY);
      me = null;
      toast("Signed out.");
      openPanel("Account", accountBody);
    }, true));
    return wrap;
  }

  function loginBody() {
    var wrap = el("form");
    var mode = "login";
    var name = field("Full name");
    var email = field("Email", "email");
    var pass = field("Password (at least 8 characters)", "password");
    var nameRow = name;
    var switchBtn = btn("Create an account instead", function () {
      mode = mode === "login" ? "register" : "login";
      name.style.display = mode === "register" ? "" : "none";
      submit.textContent = mode === "register" ? "Create account" : "Sign in";
      switchBtn.textContent = mode === "register" ? "I already have an account" : "Create an account instead";
    }, true);
    name.style.display = "none";
    var submit = el("button", "kd-btn", "Sign in");
    submit.type = "submit";
    wrap.append(nameRow, email, pass, submit, switchBtn);
    wrap.addEventListener("submit", function (e) {
      e.preventDefault();
      var url = mode === "register" ? "/api/auth/register" : "/api/auth/login";
      var body = { email: email.value, password: pass.value };
      if (mode === "register") body.name = name.value;
      post(url, body).then(function (res) {
        localStorage.setItem(TOKEN_KEY, res.token);
        me = res.user;
        toast("Welcome, " + me.name + ".");
        openPanel("Account", accountBody);
      }).catch(function (err) { toast(err.message); });
    });
    return wrap;
  }

  function loadMe() {
    if (!token()) return Promise.resolve();
    return fetchJSON("/api/me", authed()).then(function (u) { me = u; }).catch(function () {
      localStorage.removeItem(TOKEN_KEY);
      me = null;
    });
  }

  // ---------- reviews, recently viewed and suggestions on the product page ----------
  function starText(n) { return "★".repeat(n) + "☆".repeat(5 - n); }

  function productExtras() {
    var id = K.currentId();
    if (!id) return;
    var main = $("main") || document.body;
    var section = el("section");
    section.style.cssText = "padding:3rem 1.5rem;max-width:1100px;margin:0 auto;";
    var footer = $("footer");

    var recent = JSON.parse(localStorage.getItem(RECENT_KEY) || "[]").filter(function (x) { return x !== id; });
    localStorage.setItem(RECENT_KEY, JSON.stringify([id].concat(recent).slice(0, 6)));

    fetchJSON("/api/products/" + encodeURIComponent(id)).then(function (p) {
      section.append(el("h2", null, "Reviews"));
      if (!p.reviews.length) section.append(para("No reviews yet. Be the first to tell us about this piece.", true));
      p.reviews.forEach(function (r) {
        var item = el("div", "kd-row");
        var txt = el("div", "kd-grow");
        txt.append(el("strong", null, r.name + "  " + starText(r.rating)), para(r.text, true));
        if (r.photo) { var img = el("img"); img.src = r.photo; img.alt = "Customer photo"; img.style.cssText = "width:80px;height:80px;object-fit:cover;"; txt.append(img); }
        item.append(txt);
        section.append(item);
      });

      var form = el("form");
      form.style.cssText = "margin-top:1.5rem;display:grid;gap:.6rem;max-width:560px;";
      form.append(el("h3", null, "Write a review"));
      var rname = field("Your name");
      var rating = el("select", "kd-input");
      [5, 4, 3, 2, 1].forEach(function (n) { var o = el("option", null, n + " stars"); o.value = n; rating.appendChild(o); });
      var text = el("textarea", "kd-input");
      text.rows = 4;
      text.placeholder = "Your review";
      var photo = field("Photo web address (optional)");
      var send = el("button", "kd-btn", "Submit review");
      send.type = "submit";
      form.append(rname, rating, text, photo, send, para("Reviews appear once they have been checked.", true));
      form.addEventListener("submit", function (e) {
        e.preventDefault();
        post("/api/products/" + encodeURIComponent(id) + "/reviews", { name: rname.value, rating: Number(rating.value), text: text.value, photo: photo.value })
          .then(function (res) { form.reset(); toast(res.message); })
          .catch(function (err) { toast(err.message); });
      });
      section.append(form);

      var also = p.alsoLike || [];
      if (also.length) {
        section.append(el("h2", null, "You may also like"));
        also.forEach(function (x) {
          var a = el("a", "kd-result kd-link", x.name + " · " + money(x.price));
          a.href = K.PRODUCT + "?id=" + encodeURIComponent(x.id);
          section.append(a);
        });
      }
    }).catch(function () {});

    var others = recent.filter(function (x) { return K.products().some(function (p) { return p.id === x; }); });
    if (others.length) {
      section.append(el("h2", null, "Recently viewed"));
      others.forEach(function (x) {
        var item = K.products().filter(function (p) { return p.id === x; })[0];
        var a = el("a", "kd-result kd-link", item.name);
        a.href = K.PRODUCT + "?id=" + encodeURIComponent(item.id);
        section.append(a);
      });
    }
    if (footer) footer.parentNode.insertBefore(section, footer);
    else main.appendChild(section);
  }

  // ---------- footer links to the policy pages ----------
  function linkPolicyPages() {
    var map = { "Drape Care Rituals": "care", "Returns & Heirloom Vault": "returns", "Worldwide Shipping": "shipping" };
    $$("a").forEach(function (a) {
      var t = K.clean(a.textContent);
      if (map[t]) a.href = "pages.html?p=" + map[t];
    });
  }

  // ---------- pin check hook used by the product page ----------
  window.KADHA_PIN = function (pin) { pinCheck(pin); };
  // ---------- bag hook used by the header ----------
  window.KADHA_BAG = bagBody;

  // ---------- signed-in bag sync (drives the abandoned-cart reminder) ----------
  function syncBag() {
    if (!token() || !me) return;
    var cart = K.getCart();
    var items = Object.keys(cart).filter(function (k) { return cart[k].id; })
      .map(function (k) { return { id: cart[k].id, qty: cart[k].qty }; });
    fetch("/api/me/cart", authed({ method: "PUT", body: JSON.stringify({ items: items }) })).catch(function () {});
  }

  // ---------- after the page is ready ----------
  window.KADHA_READY = function () {
    showSaleBanner();
    linkPolicyPages();
    productExtras();
    loadMe().then(function () {
      setInterval(syncBag, 60000);
      document.addEventListener("visibilitychange", function () {
        if (document.visibilityState === "hidden") syncBag();
      });
    });
  };

  loadSettings();
})();
