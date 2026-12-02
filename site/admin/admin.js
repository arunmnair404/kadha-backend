/* Shared behaviour for the admin pages. Talks to the KADHA backend (/api/admin/*). */
(function () {
  "use strict";
  var TOKEN_KEY = "kd-admin";

  window.KD = {
    state: null,
    token: function () { return sessionStorage.getItem(TOKEN_KEY) || ""; },
    esc: function (s) {
      return String(s == null ? "" : s).replace(/[&<>"]/g, function (c) {
        return { "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;" }[c];
      });
    },
    money: function (n) { return "₹" + Math.round(n || 0).toLocaleString("en-IN"); },
    api: function (method, url, body) {
      return fetch(url, {
        method: method,
        headers: Object.assign({ "Content-Type": "application/json" }, KD.token() ? { Authorization: "Bearer " + KD.token() } : {}),
        body: body ? JSON.stringify(body) : undefined
      }).then(function (r) {
        return r.json().then(function (d) {
          if (r.status === 401) { sessionStorage.removeItem(TOKEN_KEY); window.location.href = "sign-in.html"; throw new Error("Signed out"); }
          if (!r.ok) throw new Error(d.error || "Something went wrong.");
          return d;
        });
      });
    },
    flash: function (msg, bad) {
      var el = document.getElementById("flash");
      if (!el) {
        el = document.createElement("div");
        el.id = "flash";
        el.className = "fixed bottom-6 right-6 z-50 px-space-lg py-space-sm rounded shadow-lg font-body-sm text-body-sm";
        document.body.appendChild(el);
      }
      el.style.background = bad ? "#8a1c2c" : "#541424";
      el.style.color = "#fff";
      el.textContent = msg;
      el.style.display = "block";
      clearTimeout(el._t);
      el._t = setTimeout(function () { el.style.display = "none"; }, 3000);
    },
    load: function () {
      return KD.api("GET", "/api/admin/state").then(function (s) {
        KD.state = s;
        var pending = (s.reviews || []).filter(function (r) { return !r.approved; }).length;
        var open = (s.orders || []).filter(function (o) { return o.status === "awaiting_payment" || o.status === "processing"; }).length;
        var bell = document.getElementById("bellCount");
        if (bell) bell.textContent = pending + open;
        var net = document.getElementById("networkStatus");
        if (net) net.textContent = (s.products || []).length + " pieces in the catalogue";
        return s;
      });
    },
    table: function (headers, rows) {
      return '<div class="overflow-x-auto"><table class="w-full"><thead><tr>' +
        headers.map(function (h) { return '<th class="font-label-caps text-label-caps uppercase tracking-widest text-outline py-3 px-3 text-left">' + h + "</th>"; }).join("") +
        "</tr></thead><tbody>" + rows.map(function (r) {
          return '<tr class="hover:bg-surface-container-low">' + r.map(function (c) {
            return '<td class="py-3 px-3 font-body-sm text-body-sm border-t border-outline-variant/30 align-top">' + c + "</td>";
          }).join("") + "</tr>";
        }).join("") + "</tbody></table></div>";
    },
    btn: function (label, attrs, ghost) {
      return '<button type="button" ' + (attrs || "") + ' class="' +
        (ghost ? "px-space-md py-1.5 bg-surface-container rounded font-label-caps text-label-caps uppercase text-primary hover:bg-primary hover:text-on-primary transition-colors"
               : "px-space-lg py-space-sm bg-primary text-on-primary rounded font-label-caps text-label-caps uppercase tracking-wider hover:bg-primary-container transition-colors") +
        '">' + label + "</button>";
    },
    card: function (title, inner) {
      return '<section class="bg-surface-container-lowest rounded-lg p-space-lg shadow-sm"><h2 class="font-headline-md text-headline-md text-primary mb-space-md">' + title + "</h2>" + inner + "</section>";
    },
    input: 'w-full px-space-sm py-2 bg-surface-container-low rounded font-body-sm text-body-sm text-on-surface focus:outline-none focus:ring-1 focus:ring-primary',
    label: 'block font-label-caps text-label-caps uppercase tracking-widest text-outline mb-1'
  };

  // Sign out
  document.addEventListener("click", function (e) {
    var b = e.target.closest && e.target.closest("#signOut");
    if (b) {
      sessionStorage.removeItem(TOKEN_KEY);
      window.location.href = "sign-in.html";
    }
  });

  // Search box in the header filters the rows of the current table
  document.addEventListener("input", function (e) {
    if (e.target && e.target.id === "adminSearch" && window.filterRows) window.filterRows(e.target.value);
  });

  // Every page except the sign-in needs a session
  if (!KD.token() && !/sign-in\.html$/.test(location.pathname)) {
    window.location.href = "sign-in.html";
  }
})();
