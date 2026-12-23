import { api, badge, cities, cityOptions, day, dialog, hour, html, isoDay, money, onClick, onSubmit, partial, run, session, sign, stars, when } from './core.js';

const query = data => new URLSearchParams(Object.entries(data).filter(([, v]) => v)).toString();

export async function search(main, _, params) {
  const [list, popular] = await Promise.all([cities(), api('/api/recommendations/popular-routes?limit=4').catch(() => [])]);
  const p = Object.fromEntries(params);
  const name = id => list.find(c => c.id === id)?.name;
  main.innerHTML = String(html`
    <h1>Où allez-vous ?</h1>
    <form class="grid search" id="search">
      <label>Départ<select name="departureCityId">${cityOptions(list, p.departureCityId, 'Toutes les villes')}</select></label>
      <label>Arrivée<select name="destinationCityId">${cityOptions(list, p.destinationCityId, 'Toutes les villes')}</select></label>
      <label>Date<input type="date" name="date" min="${isoDay()}" value="${p.date}"></label>
      <label>Places<input type="number" name="minSeats" min="1" max="8" value="${p.minSeats || 1}"></label>
      <label>Prix maximum (DT)<input type="number" name="maxPrice" min="0" step="0.5" value="${p.maxPrice}"></label>
      <label>Note minimum<input type="number" name="minReputation" min="1" max="5" step="0.5" value="${p.minReputation}"></label>
      <label>Trier par<select name="sort">${[['departure', 'Heure de départ'], ['price', 'Prix'], ['reputation', 'Note du conducteur']].map(([v, t]) => html`<option value="${v}" ${p.sort === v ? html`selected` : ''}>${t}</option>`)}</select></label>
      <button>Rechercher</button>
    </form>
    ${popular.length ? html`<p>Liaisons les plus réservées : ${popular.map((r, i) => html`${i ? ', ' : ''}<a href="#/?departureCityId=${r.departureCityId}&destinationCityId=${r.destinationCityId}">${name(r.departureCityId)} – ${name(r.destinationCityId)}</a>`)}</p>` : ''}
    <div id="results"><p class="empty">Recherche des trajets…</p></div>`);
  onSubmit(main, '#search', data => { location.hash = `#/?${query(data)}`; });
  const results = main.querySelector('#results');
  const found = await api(`/api/rides?${query(p)}`);
  results.innerHTML = String(html`${partial(found.unavailableSections)}
    ${found.content.length ? html`<ul class="signs">${found.content.map(({ ride, driverReputation }) => html`<li>${sign(ride)}<p class="under">Départ : ${ride.meetingPoint}<br>Conducteur : ${stars(driverReputation)}</p></li>`)}</ul>`
      : html`<p class="empty">Aucun trajet ne correspond. Élargissez la date ou le prix, ou choisissez une ville voisine.</p>`}`);
}

export async function ride(main, [id]) {
  const full = await api(`/api/rides/${id}/full`);
  const r = full.ride, me = session.get();
  const open = r.status === 'PUBLISHED' && r.availableSeats > 0;
  main.innerHTML = String(html`${sign(r, { link: false })}${partial(full.unavailableSections)}
    <div class="columns"><section><h2>Le trajet</h2><dl>
      <dt>Rendez-vous</dt><dd>${r.meetingPoint}</dd><dt>Départ</dt><dd>${when(r.departureTime)}</dd>
      <dt>Places libres</dt><dd>${r.availableSeats} sur ${r.totalSeats}</dd><dt>État</dt><dd>${badge(r.status)}</dd>
      <dt>Conducteur</dt><dd>${full.driver?.firstName || '–'}</dd><dt>Note</dt><dd>${stars(full.driverReputation)}</dd>
      <dt>Voiture</dt><dd>${full.vehicle ? `${full.vehicle.brand} ${full.vehicle.model}, ${full.vehicle.color}` : '–'}</dd></dl>
      ${me ? html`<button class="plain small" data-reviews>Lire les avis sur ce conducteur</button>` : ''}</section>
    <section><h2>Réserver</h2>${!open ? html`<p>Ce trajet n'accepte plus de réservation.</p>`
      : !me ? html`<p>Connectez-vous pour réserver une place.</p><a class="button" href="#/connexion?retour=/trajet/${r.id}">Se connecter</a>`
      : me.userId === r.driverId ? html`<p>C'est votre trajet. Vous le gérez dans <a href="#/conducteur/trajets">Mes trajets</a>.</p>`
      : html`<form class="stack" id="book">
        <label>Places<input type="number" name="seats" min="1" max="${r.availableSeats}" value="1" required></label>
        <label>Numéro de carte<input name="cardNumber" inputmode="numeric" pattern="[0-9]{12,19}" autocomplete="off" required aria-describedby="card-help"></label>
        <p id="card-help">Paiement simulé : n'entrez pas une vraie carte. Essayez 4242424242424242 (acceptée) ou 4000000000000002 (refusée).</p>
        <p>Total : <strong id="total">${money(r.pricePerSeat)}</strong></p>
        <button>Payer et réserver</button></form>`}</section></div>`);
  main.querySelector('[name=seats]')?.addEventListener('input', e => { main.querySelector('#total').textContent = money(e.target.value * r.pricePerSeat); });
  onSubmit(main, '#book', async (data, button) => {
    const ok = await run(button, () => api('/api/bookings', { method: 'POST', body: { rideId: r.id, seats: Number(data.seats), cardNumber: data.cardNumber } }), 'Place réservée et payée.');
    if (ok) location.hash = '#/reservations';
  });
  onClick(main, '[data-reviews]', async (_, button) => {
    const list = await run(button, () => api(`/api/reviews/user/${r.driverId}`));
    if (list) reviewList(list);
  });
}

function reviewList(list) {
  const box = dialog('Avis sur le conducteur', list.length ? list.map(v => html`<div><strong>${v.rating}/5</strong> <span>${v.comment || 'Sans commentaire'}</span><br>
    <button type="button" class="plain small" data-report="${v.id}">Signaler cet avis</button></div>`) : html`<p>Aucun avis pour le moment.</p>`);
  onClick(box, '[data-report]', ({ report }) => dialog('Signaler un avis', html`<label>Pourquoi cet avis pose-t-il problème ?<textarea name="reason" maxlength="500" required></textarea></label>`,
    (data, button) => run(button, () => api(`/api/reviews/${report}/report`, { method: 'POST', body: data }), 'Avis signalé.'), 'Signaler'));
}

export function rate(rideId, targetUserId, reload) {
  dialog('Donner un avis', html`<label>Note<select name="rating">${[5, 4, 3, 2, 1].map(n => html`<option>${n}</option>`)}</select></label>
    <label>Commentaire<textarea name="comment" maxlength="500"></textarea></label>`, async (data, button) => {
    const ok = await run(button, () => api('/api/reviews', { method: 'POST', body: { rideId: Number(rideId), targetUserId: Number(targetUserId), rating: Number(data.rating), comment: data.comment } }), 'Avis publié.');
    if (ok) reload();
    return ok;
  }, 'Publier');
}

export async function dashboard(main, _, __, reload) {
  const d = await api('/api/users/me/dashboard');
  const levels = { NEW: 'Nouveau membre', STANDARD: 'Membre', TRUSTED: 'Membre de confiance', TOP: 'Membre exemplaire' };
  main.innerHTML = String(html`<h1>Bonjour ${d.firstName}</h1>${partial(d.unavailableSections)}
    <div class="columns"><section><h2>Votre compte</h2><dl><dt>Niveau</dt><dd>${levels[d.trustLevel] || '–'}</dd><dt>Votre note</dt><dd>${stars(d)}</dd>
      <dt>Dépensé</dt><dd>${money(d.payments?.totalSpent)}</dd><dt>Remboursé</dt><dd>${money(d.payments?.totalRefunded)}</dd></dl></section>
    <section><h2>Avis à donner</h2>${d.reviewsToWrite?.length ? d.reviewsToWrite.map(r => html`<p>Trajet n° ${r.rideId}, jusqu'au ${day(r.expiresAt)}
      <button class="small" data-ride="${r.rideId}" data-target="${r.targetUserId}">Donner un avis</button></p>`) : html`<p class="empty">Aucun avis en attente. Ils apparaissent ici à la fin de chaque trajet.</p>`}</section></div>
    <h2>Compte</h2><button class="danger small" data-close-account>Fermer mon compte</button>`);
  onClick(main, '[data-ride]', x => rate(x.ride, x.target, reload));
  onClick(main, '[data-close-account]', () => dialog('Fermer votre compte ?', html`<p>Vous ne pourrez plus vous connecter. Terminez ou annulez d'abord vos trajets et réservations.</p>`, async (_, button) => {
    const ok = await run(button, async () => { await api('/api/users/me', { method: 'DELETE' }); return true; }, 'Compte fermé.');
    if (ok) { session.set(null); location.hash = '#/'; }
    return ok;
  }, 'Fermer mon compte'));
}

export async function bookings(main, _, __, reload) {
  const list = await api('/api/bookings/mine');
  // Le bouton d'avis n'apparait que tant qu'un avis est attendu.
  const toReview = list.some(b => b.status === 'COMPLETED') ? ((await api('/api/users/me/dashboard').catch(() => null))?.reviewsToWrite || []).map(r => r.rideId) : [];
  const rides = Object.fromEntries(await Promise.all([...new Set(list.map(b => b.rideId))].map(async id => [id, await api(`/api/rides/${id}`).catch(() => null)])));
  main.innerHTML = String(html`<h1>Mes réservations</h1>${list.length ? html`<ul class="signs">${list.map(b => html`<li>
    ${rides[b.rideId] ? sign(rides[b.rideId], { extra: `${b.seats} place${b.seats > 1 ? 's' : ''}` }) : html`<h3>Trajet n° ${b.rideId}</h3>`}
    <div class="under"><p>${badge(b.status, b.status === 'CANCELLED' ? 'Annulée' : b.status === 'COMPLETED' ? 'Terminée' : null)} Réservation n° ${b.id}, ${money(b.totalPrice)} ${b.paymentStatus ? badge({ COMPLETED: 'PAID' }[b.paymentStatus] || b.paymentStatus) : ''}</p>
    ${b.status === 'CONFIRMED' ? html`<button class="danger small" data-cancel="${b.id}">Annuler la réservation</button>` : ''}
    ${toReview.includes(b.rideId) ? html`<button class="small" data-rate="${b.rideId}" data-target="${b.driverId}">Donner un avis</button>` : ''}</div></li>`)}</ul>`
    : html`<p class="empty">Vous n'avez pas encore réservé.</p><a class="button" href="#/">Chercher un trajet</a>`}`);
  onClick(main, '[data-cancel]', async ({ cancel }, button) => {
    const ok = await run(button, () => api(`/api/bookings/${cancel}`, { method: 'DELETE' }), r => ({ REFUNDED: 'Réservation annulée et remboursée.', NOT_PAID: 'Réservation annulée.', PENDING: 'Réservation annulée. Le remboursement arrive dans un instant.' })[r.refund]);
    if (ok) reload();
  });
  onClick(main, '[data-rate]', x => rate(x.rate, x.target, reload));
}

export async function payments(main) {
  const list = await api('/api/payments/mine');
  main.innerHTML = String(html`<h1>Mes paiements</h1>${list.length ? html`<div class="scroll"><table><thead><tr><th>Date</th><th>Réservation</th><th>Carte</th><th class="num">Montant</th><th>État</th></tr></thead><tbody>
    ${list.map(p => html`<tr><td>${when(p.paymentDate)}</td><td>n° ${p.bookingId}</td><td>•••• ${p.cardLast4}</td><td class="num">${money(p.amount)}</td><td>${badge(p.status === 'COMPLETED' ? 'PAID' : p.status)}</td></tr>`)}</tbody></table></div>` : html`<p class="empty">Aucun paiement.</p>`}`);
}

export async function advice(main) {
  const [list, drivers] = await Promise.all([cities(), api('/api/recommendations/drivers').catch(() => ({ content: [], unavailableSections: [] }))]);
  const id = n => list.find(c => c.name === n)?.id;
  main.innerHTML = String(html`<h1>Trajets conseillés</h1><p>Classés selon votre horaire, votre budget, la note du conducteur et vos trajets passés.</p>
    <form class="grid search" id="advice"><label>Départ<select name="fromCityId" required>${cityOptions(list, id('Tunis'))}</select></label>
      <label>Arrivée<select name="toCityId" required>${cityOptions(list, id('Sousse'))}</select></label>
      <label>Date<input type="date" name="date" value="${isoDay(1)}" min="${isoDay()}" required></label><label>Heure souhaitée<input type="time" name="preferredTime" value="08:00" required></label>
      <label>Budget (DT)<input type="number" name="maxPrice" min="0" step="0.5" value="30" required></label><label>Places<input type="number" name="minSeats" min="1" max="8" value="1" required></label>
      <button>Me conseiller</button></form><div id="results"></div>
    <h2>Conducteurs fiables</h2>${partial(drivers.unavailableSections)}${drivers.content.length ? html`<div class="scroll"><table><tbody>${drivers.content.map(d => html`<tr><td>${d.firstName || `Conducteur n° ${d.driverId}`}</td><td>${stars(d)}</td><td>${d.verified ? badge('VERIFIED', 'Véhicule vérifié') : ''}</td></tr>`)}</tbody></table></div>` : html`<p class="empty">Aucun conducteur vérifié pour le moment.</p>`}`);
  onSubmit(main, '#advice', async (data, button) => {
    const found = await run(button, () => api(`/api/recommendations?${query(data)}`));
    if (found) main.querySelector('#results').innerHTML = String(found.length ? html`<ul class="signs">${found.map(r => html`<li>${sign({ ...r, departureCity: r.fromCity, destinationCity: r.toCity, pricePerSeat: r.price })}<p class="under"><strong>${Math.round(r.score)} sur 100.</strong> ${r.explanation}</p></li>`)}</ul>`
      : html`<p class="empty">Aucun trajet ce jour-là avec ce budget. Essayez une autre date.</p>`);
  });
}
