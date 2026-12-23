"use strict";
// Passenger flow for B-B1: login -> choose a ride -> book and pay -> confirmation.
// Every call goes through the page's own origin (the Gateway when opened on 8089).
// The token lives only in this page's memory: reloading the page logs out.
const el = id => document.getElementById(id);
const labels = {PENDING: "En attente", CONFIRMED: "Confirmée", CANCELLED: "Annulée", COMPLETED: "Terminée"};

// Same rides as Booking's fake Ride (StubRideClient), until the real Ride service is plugged in.
const RIDES = [
  {id: 2, when: "Départ demain", driver: 4, price: 5, tag: "Disponible"},
  {id: 6, when: "Départ dans 2 jours", driver: 1, price: 6, tag: "Disponible"},
  {id: 7, when: "Départ dans 3 jours", driver: 2, price: 3.5, tag: "Disponible"},
  {id: 8, when: "Départ dans 4 jours", driver: 6, price: 7, tag: "Disponible"},
  {id: 3, when: "Parti il y a 2 h", driver: 4, price: 5, tag: "Test · déjà parti", expect: "409"},
  {id: 4, when: "Plus aucune place", driver: 5, price: 8.5, tag: "Test · complet", expect: "409"},
  {id: 5, when: "Annulé par le conducteur", driver: 6, price: 4, tag: "Test · annulé", expect: "409"},
  {id: 99, when: "Trajet inconnu", driver: null, price: null, tag: "Test · inexistant", expect: "404"}
];
const VIEWS = ["view-login", "view-rides", "view-checkout", "view-result", "view-mine"];
const STEP = {"view-login": 1, "view-rides": 2, "view-checkout": 3, "view-result": 4, "view-mine": 0};
let token = null, user = null, selected = null, busy = false;

function message(text, error = false) {
  el("message").textContent = text;
  el("message").classList.toggle("error", error);
  el("message").hidden = false;
}

function show(view) {
  el("message").hidden = true;
  for (const v of VIEWS) el(v).hidden = v !== view;
  el("session").hidden = !user;
  const step = STEP[view];
  el("stepper").hidden = step === 0;
  document.querySelectorAll("#stepper li").forEach((li, i) => {
    li.classList.toggle("active", i + 1 === step);
    li.classList.toggle("done", i + 1 < step);
  });
  document.querySelectorAll(".nav-link").forEach(b => b.classList.toggle("current", b.dataset.go === view));
  window.scrollTo({top: 0});
}

async function call(path, options = {}) {
  const headers = {};
  if (options.json !== undefined) headers["Content-Type"] = "application/json";
  if (options.auth && token) headers["Authorization"] = "Bearer " + token;
  const response = await fetch(path, {method: options.method || "GET", headers,
    body: options.json !== undefined ? JSON.stringify(options.json) : undefined});
  const text = await response.text();
  let body = null;
  try { body = text ? JSON.parse(text) : null; } catch { body = text; }
  return {status: response.status, ok: response.ok, body};
}

async function run(fn) {
  if (busy) return;
  busy = true;
  const buttons = [...document.querySelectorAll("button")];
  buttons.forEach(b => b.disabled = true);
  try { await fn(); }
  catch (e) { message(e.message || "Service indisponible", true); }
  finally { busy = false; buttons.forEach(b => b.disabled = false); }
}

const money = v => Number(v).toFixed(2) + " TND";

function definition(parent, pairs) {
  const dl = document.createElement("dl");
  for (const [k, v] of pairs) {
    const dt = document.createElement("dt"); dt.textContent = k;
    const dd = document.createElement("dd"); dd.textContent = v;
    dl.append(dt, dd);
  }
  parent.append(dl);
}

function badge(text, ok) {
  const span = document.createElement("span");
  span.className = "code " + (ok ? "ok" : "ko");
  span.textContent = text;
  return span;
}

/* ---------- Étape 1 : connexion ---------- */

/** Reads the token's payload for display only: Booking verifies the signature itself. */
function readToken(jwt) {
  const part = jwt.split(".")[1];
  if (!part) throw new Error("Ce texte n'est pas un jeton JWT.");
  const json = atob(part.replace(/-/g, "+").replace(/_/g, "/").padEnd(Math.ceil(part.length / 4) * 4, "="));
  return JSON.parse(decodeURIComponent(escape(json)));
}

function signIn(jwt, info) {
  const claims = readToken(jwt);
  const id = info.userId ?? claims.userId ?? (/^\d+$/.test(String(claims.sub)) ? Number(claims.sub) : null);
  token = jwt;
  user = {id: id === null ? null : Number(id), roles: [].concat(info.roles || claims.roles || [])};
  el("who").textContent = (user.id === null ? "Utilisateur" : "Utilisateur #" + user.id) + " · " + (user.roles.join(", ") || "sans rôle");
  renderRides();
  show("view-rides");
}

el("login").onsubmit = e => {
  e.preventDefault();
  run(async () => {
    const r = await call("/api/auth/login", {method: "POST", json: {email: el("email").value, password: el("password").value}});
    el("password").value = "";
    if (!r.ok || !r.body || !r.body.token) {
      throw new Error("Connexion refusée (" + r.status + ")" + (r.body && r.body.message ? " : " + r.body.message : "."));
    }
    signIn(r.body.token, r.body);
    message("Bienvenue ! Choisissez un trajet.");
  });
};

el("paste").onsubmit = e => {
  e.preventDefault();
  run(async () => {
    signIn(el("token").value.trim(), {});
    el("token").value = "";
    message("Connecté en mode test.");
  });
};

el("logout").onclick = () => {
  token = null; user = null; selected = null;
  el("rows").replaceChildren();
  show("view-login");
  message("Vous êtes déconnecté.");
};

/* ---------- Étape 2 : choisir un trajet ---------- */

function renderRides() {
  const list = el("ride-list");
  list.replaceChildren();
  for (const ride of RIDES) {
    const card = document.createElement("article");
    card.className = "card ride-card";
    const tag = document.createElement("span");
    tag.className = "tag" + (ride.expect ? " test" : "");
    tag.textContent = ride.tag;
    const title = document.createElement("h3"); title.textContent = "Trajet #" + ride.id;
    const price = document.createElement("p"); price.className = "price";
    price.textContent = ride.price === null ? "—" : ride.price.toFixed(3) + " TND ";
    if (ride.price !== null) { const s = document.createElement("small"); s.textContent = "/ place"; price.append(s); }
    const when = document.createElement("p"); when.className = "meta"; when.textContent = ride.when;
    const driver = document.createElement("p"); driver.className = "meta";
    driver.textContent = ride.driver === null ? "Conducteur inconnu" : "Conducteur #" + ride.driver;
    const choose = document.createElement("button");
    choose.type = "button"; choose.className = "button " + (ride.expect ? "secondary" : "primary");
    choose.textContent = "Réserver";
    choose.onclick = () => openCheckout(ride);
    card.append(tag, title, price, when, driver, choose);
    list.append(card);
  }
}

/* ---------- Étape 3 : réserver et payer ---------- */

function openCheckout(ride) {
  selected = ride;
  const dl = el("ride-summary");
  dl.replaceChildren();
  for (const [k, v] of [["Trajet", "#" + ride.id], ["Départ", ride.when],
      ["Conducteur", ride.driver === null ? "inconnu" : "#" + ride.driver],
      ["Prix", ride.price === null ? "—" : ride.price.toFixed(3) + " TND / place"]]) {
    const dt = document.createElement("dt"); dt.textContent = k;
    const dd = document.createElement("dd"); dd.textContent = v;
    dl.append(dt, dd);
  }
  const warnings = [];
  if (ride.expect) warnings.push("Trajet de test : Booking doit refuser (" + ride.expect + ").");
  if (user && ride.driver === user.id) warnings.push("Vous êtes le conducteur de ce trajet : Booking doit refuser (409).");
  el("ride-warning").textContent = warnings.join(" ");
  el("ride-warning").hidden = warnings.length === 0;
  el("seats").value = 1;
  el("card").value = "4242424242424242";
  updateTotal();
  show("view-checkout");
}

function updateTotal() {
  const seats = Math.max(1, Number(el("seats").value) || 1);
  if (!selected || selected.price === null) {
    el("total").textContent = "—";
    el("pay").textContent = "Réserver et payer";
  } else {
    el("total").textContent = money(selected.price * seats);
    el("pay").textContent = "Payer " + money(selected.price * seats);
  }
}
el("seats").oninput = updateTotal;

async function myBookings() {
  const r = await call("/dev/bookings");
  if (!r.ok) throw new Error("Liste des réservations indisponible (" + r.status + ").");
  return r.body.filter(b => b.passengerId === user.id).sort((a, b) => b.id - a.id);
}

el("checkout").onsubmit = e => {
  e.preventDefault();
  run(async () => {
    const before = user.id === null ? [] : await myBookings();
    const lastBefore = before.length ? before[0].id : 0;
    const r = await call("/api/bookings", {method: "POST", auth: true,
      json: {rideId: selected.id, seats: Number(el("seats").value), cardNumber: el("card").value}});
    show("view-result");
    renderResult(r);
    if (r.ok) {
      await showPaymentSide(r.body.booking.id);
    } else if (user.id !== null) {
      // A refused payment still leaves a CANCELLED booking: show that nothing was charged for it.
      const after = await myBookings();
      const created = after.find(b => b.id > lastBefore);
      if (created) await showPaymentSide(created.id);
      else el("payment-result").textContent = "Aucune réservation créée : Booking a refusé avant tout paiement.";
    }
  });
};

/* ---------- Étape 4 : confirmation ---------- */

function renderResult(r) {
  const box = el("result");
  box.replaceChildren();
  el("payment-result").textContent = "—";
  if (r.ok) {
    el("result-title").textContent = "Réservation confirmée";
    const b = r.body.booking, p = r.body.payment;
    box.append(badge(r.status + " · confirmée et payée", true));
    definition(box, [["Réservation", "#" + b.id], ["Statut", labels[b.status] || b.status], ["Trajet", "#" + b.rideId],
      ["Places", b.seats], ["Montant", money(b.totalPrice)], ["Paiement", "#" + p.id + " · " + p.status],
      ["Carte", "•••• " + p.cardLast4]]);
  } else {
    el("result-title").textContent = "Réservation refusée";
    box.append(badge(r.status + " · refusée", false));
    const p = document.createElement("p");
    p.textContent = (r.body && r.body.message) || "Erreur sans message.";
    box.append(p);
  }
}

async function paymentsOf(bookingId) {
  const r = await call("/api/payments/booking/" + bookingId);
  if (!r.ok) return null;
  return Array.isArray(r.body) ? r.body : (r.body ? [r.body] : []);
}

async function showPaymentSide(bookingId) {
  const list = await paymentsOf(bookingId);
  const box = el("payment-result");
  box.replaceChildren();
  if (list === null) { box.textContent = "Payment ne répond pas."; return; }
  if (list.length === 0) {
    box.append(badge("Aucun paiement", true));
    box.append(document.createTextNode(" pour la réservation #" + bookingId + " : rien n'a été prélevé."));
    return;
  }
  for (const p of list) {
    definition(box, [["Paiement", "#" + p.id], ["Réservation", "#" + p.bookingId], ["Payeur", "#" + p.payerId],
      ["Montant", money(p.amount)], ["Statut", p.status]]);
  }
}

/* ---------- Mes réservations ---------- */

async function refresh() {
  el("rows").replaceChildren();
  if (!user || user.id === null) { el("empty").hidden = false; return; }
  const mine = (await myBookings()).slice(0, 15);
  el("empty").hidden = mine.length > 0;
  for (const b of mine) {
    const row = document.createElement("tr");
    for (const value of ["#" + b.id, "#" + b.rideId, b.seats, money(b.totalPrice)]) {
      const td = document.createElement("td"); td.textContent = value; row.append(td);
    }
    const statusCell = document.createElement("td");
    const s = document.createElement("span"); s.className = "badge " + b.status; s.textContent = labels[b.status] || b.status;
    statusCell.append(s); row.append(statusCell);
    const payments = await paymentsOf(b.id);
    const payCell = document.createElement("td");
    payCell.textContent = payments === null ? "Payment indisponible"
      : payments.length === 0 ? "Aucun paiement" : payments.map(p => "#" + p.id + " " + p.status).join(", ");
    row.append(payCell);
    const h = await call("/dev/bookings/" + b.id + "/history");
    const histCell = document.createElement("td"); histCell.className = "history";
    histCell.textContent = h.ok ? h.body.map(x => labels[x.newStatus] || x.newStatus).join(" → ") : "—";
    row.append(histCell);
    el("rows").append(row);
  }
}
el("refresh").onclick = () => run(refresh);

/* ---------- Navigation ---------- */

document.querySelectorAll("[data-go]").forEach(button => {
  button.addEventListener("click", () => {
    const view = button.dataset.go;
    if (view === "view-mine") run(async () => { show("view-mine"); await refresh(); });
    else show(view);
  });
});

show("view-login");
