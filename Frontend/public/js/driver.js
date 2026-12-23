import { api, badge, cities, cityOptions, dialog, html, isoDay, money, onClick, onSubmit, partial, run, session, sign, stars, when } from './core.js';
import { rate } from './passenger.js';

const DOCS = { DRIVER_LICENSE: 'Permis de conduire', VEHICLE_REGISTRATION: 'Carte grise', INSURANCE: 'Assurance' };
const vehicleFields = (v = {}) => html`<label>Marque<input name="brand" maxlength="80" value="${v.brand}" required></label><label>Modèle<input name="model" maxlength="80" value="${v.model}" required></label>
  <label>Immatriculation<input name="plate" maxlength="20" value="${v.plate}" required></label><label>Places passagers<input type="number" name="seats" min="1" max="8" value="${v.seats || 4}" required></label>
  <label>Couleur<input name="color" maxlength="40" value="${v.color}" required></label>`;
const vehicleBody = d => ({ ...d, seats: Number(d.seats) });

export async function vehicles(main, _, __, reload) {
  const o = await api('/api/vehicles/me/overview');
  const newDriver = !session.has('DRIVER') && o.vehicles.some(v => v.status === 'VERIFIED');
  main.innerHTML = String(html`<h1>Mes véhicules</h1>${partial(o.unavailableSections)}
    ${newDriver ? html`<p class="notice">Votre véhicule est vérifié : vous êtes conducteur. Déconnectez-vous puis reconnectez-vous pour publier un trajet.</p>` : ''}
    ${o.vehicles.length ? html`<div class="scroll"><table><thead><tr><th>Véhicule</th><th>Plaque</th><th class="num">Places</th><th class="num">Trajets faits</th><th>État</th><th></th></tr></thead><tbody>
      ${o.vehicles.map(v => html`<tr><td>${v.brand} ${v.model}, ${v.color}</td><td>${v.plate}</td><td class="num">${v.seats}</td><td class="num">${v.completedRides}</td>
        <td>${v.suspended ? badge('DISABLED', 'Suspendu') : badge(v.status)} ${v.maintenanceDue ? badge('PENDING', 'Entretien à faire') : ''}</td>
        <td class="actions"><button class="plain small" data-docs="${v.id}">Documents</button><button class="plain small" data-edit="${v.id}">Modifier</button>
        ${v.maintenanceDue ? html`<button class="small" data-maintained="${v.id}">Entretien fait</button>` : ''}<button class="danger small" data-delete="${v.id}">Supprimer</button></td></tr>`)}</tbody></table></div>`
      : html`<p>Ajoutez votre voiture et vos documents. Un administrateur les vérifie, puis vous pouvez publier des trajets.</p>`}
    <h2>Ajouter un véhicule</h2><form class="grid" id="vehicle">${vehicleFields()}<button>Ajouter</button></form>`);
  onSubmit(main, '#vehicle', async (d, b) => { if (await run(b, () => api('/api/vehicles', { method: 'POST', body: vehicleBody(d) }), 'Véhicule ajouté. Joignez maintenant vos documents.')) reload(); });
  onClick(main, '[data-edit]', ({ edit }) => dialog('Modifier le véhicule', html`${vehicleFields(o.vehicles.find(v => v.id === Number(edit)))}<p>Changer la plaque ou le nombre de places relance la vérification.</p>`, async (d, b) => {
    const ok = await run(b, () => api(`/api/vehicles/${edit}`, { method: 'PUT', body: vehicleBody(d) }), 'Véhicule modifié.'); if (ok) reload(); return ok;
  }));
  onClick(main, '[data-maintained]', async (d, b) => { if (await run(b, () => api(`/api/vehicles/${d.maintained}/maintenance-done`, { method: 'POST' }), 'Entretien enregistré.')) reload(); });
  onClick(main, '[data-delete]', async (d, b) => { if (await run(b, async () => { await api(`/api/vehicles/${d.delete}`, { method: 'DELETE' }); return true; }, 'Véhicule supprimé.')) reload(); });
  onClick(main, '[data-docs]', async ({ docs }, b) => {
    const list = await run(b, () => api(`/api/vehicles/${docs}/documents`));
    if (list) dialog('Documents', html`${list.length ? html`<ul>${list.map(x => html`<li>${DOCS[x.type]}, ajouté ${when(x.uploadedAt)}</li>`)}</ul>` : html`<p>Aucun document joint.</p>`}
      <label>Type<select name="type">${Object.entries(DOCS).map(([k, t]) => html`<option value="${k}">${t}</option>`)}</select></label>
      <label>Fichier PDF, PNG ou JPEG (2 Mo maximum)<input type="file" name="file" accept=".pdf,.png,.jpg,.jpeg" required></label>`, (d, button) => {
      const form = new FormData(); form.append('type', d.type); form.append('file', d.file);
      return run(button, () => api(`/api/vehicles/${docs}/documents`, { method: 'POST', body: form }), 'Document ajouté.');
    }, 'Ajouter');
  });
}

const rideFields = (list, cars, r = {}) => html`<label>Véhicule<select name="vehicleId" required>${cars.map(v => html`<option value="${v.id}" ${v.id === r.vehicleId ? html`selected` : ''}>${v.brand} ${v.model} (${v.seats} places)</option>`)}</select></label>
  <label>Départ<select name="departureCityId" required>${cityOptions(list, r.departureCityId, 'Choisir')}</select></label><label>Arrivée<select name="destinationCityId" required>${cityOptions(list, r.destinationCityId, 'Choisir')}</select></label>
  <label>Lieu de rendez-vous<input name="meetingPoint" maxlength="255" value="${r.meetingPoint}" required></label>
  <label>Date et heure<input type="datetime-local" name="departureTime" min="${isoDay()}T00:00" value="${r.departureTime?.slice(0, 16)}" required></label>
  <label>Prix par place (DT)<input type="number" name="pricePerSeat" min="0" step="0.5" value="${r.pricePerSeat}" required></label>
  <label>Places proposées<input type="number" name="totalSeats" min="1" max="8" value="${r.totalSeats || 3}" required></label>`;
const rideBody = d => ({ vehicleId: Number(d.vehicleId), departureCityId: Number(d.departureCityId), destinationCityId: Number(d.destinationCityId), meetingPoint: d.meetingPoint, departureTime: `${d.departureTime}:00`, pricePerSeat: Number(d.pricePerSeat), totalSeats: Number(d.totalSeats) });

export async function rides(main, _, __, reload) {
  const [list, mine, all] = await Promise.all([cities(), api('/api/rides/mine'), api('/api/vehicles/me')]);
  const cars = all.filter(v => v.status === 'VERIFIED' && !v.suspended);
  main.innerHTML = String(html`<h1>Mes trajets</h1>
    ${cars.length ? html`<h2>Publier un trajet</h2><form class="grid" id="publish">${rideFields(list, cars)}<button>Publier</button></form>` : html`<p class="notice">Il vous faut un véhicule vérifié pour publier. <a href="#/conducteur/vehicules">Voir mes véhicules</a></p>`}
    <h2>Trajets publiés</h2>${mine.length ? html`<ul class="signs">${mine.map(r => html`<li>${sign(r)}<div class="under actions">${badge(r.status)}
      <button class="plain small" data-people="${r.id}">Passagers</button>
      ${['PUBLISHED', 'FULL'].includes(r.status) ? html`<button class="plain small" data-edit="${r.id}">Modifier</button>${new Date(r.departureTime) <= new Date() ? html`<button class="small" data-finish="${r.id}">Terminer le trajet</button>` : ''}<button class="danger small" data-cancel="${r.id}">Annuler le trajet</button>` : ''}</div></li>`)}</ul>` : html`<p class="empty">Aucun trajet publié.</p>`}`);
  onSubmit(main, '#publish', async (d, b) => { if (await run(b, () => api('/api/rides', { method: 'POST', body: rideBody(d) }), 'Trajet publié.')) reload(); });
  onClick(main, '[data-edit]', ({ edit }) => dialog('Modifier le trajet', rideFields(list, cars, mine.find(r => r.id === Number(edit))), async (d, b) => {
    const ok = await run(b, () => api(`/api/rides/${edit}`, { method: 'PUT', body: rideBody(d) }), 'Trajet modifié.'); if (ok) reload(); return ok;
  }));
  onClick(main, '[data-cancel]', ({ cancel }) => dialog('Annuler ce trajet ?', html`<p>Toutes les réservations seront annulées et remboursées.</p>`, async (_, b) => {
    const ok = await run(b, () => api(`/api/rides/${cancel}/cancel`, { method: 'PUT' }), 'Trajet annulé. Les passagers sont remboursés.'); if (ok) reload(); return ok;
  }, 'Annuler le trajet'));
  onClick(main, '[data-finish]', async ({ finish }, b) => { if (await run(b, () => api(`/api/bookings/ride/${finish}/complete-ride`, { method: 'POST' }), r => `Trajet terminé, ${r.completedBookings} réservation(s) clôturée(s).`)) reload(); });
  onClick(main, '[data-people]', async ({ people }, b) => {
    const found = await run(b, () => api(`/api/bookings/ride/${people}`));
    if (!found) return;
    const box = dialog('Passagers', html`${partial(found.unavailableSections)}${found.passengers.length ? found.passengers.map(({ booking, contact }) => html`<p><strong>${contact?.fullName || `Passager n° ${booking.passengerId}`}</strong>, ${booking.seats} place(s) ${badge(booking.status)}<br>${contact?.email || ''}
      ${booking.status === 'COMPLETED' ? html`<button type="button" class="small" data-target="${booking.passengerId}">Donner un avis</button>` : ''}</p>`) : html`<p>Aucune réservation.</p>`}`);
    onClick(box, '[data-target]', ({ target }) => { box.close(); rate(people, target, reload); });
  });
}

export async function earnings(main) {
  const e = await api('/api/payments/driver/earnings');
  main.innerHTML = String(html`<h1>Mes revenus</h1>${partial(e.unavailableSections)}<dl><dt>Total gagné</dt><dd>${money(e.total)}</dd>
    ${e.rides ? html`<dt>Trajets</dt><dd>${e.rides.completed} terminés, ${e.rides.active} à venir, ${e.rides.cancelled} annulés</dd>` : ''}
    ${e.bookings ? html`<dt>Réservations</dt><dd>${e.bookings.completed} terminées, ${e.bookings.confirmed} confirmées</dd>` : ''}</dl>
    ${e.lines.length ? html`<div class="scroll"><table><thead><tr><th>Date</th><th>Trajet</th><th>Réservation</th><th class="num">Montant</th></tr></thead><tbody>${e.lines.map(l => html`<tr><td>${when(l.earnedAt)}</td><td>n° ${l.rideId}</td><td>n° ${l.bookingId}</td><td class="num">${money(l.amount)} ${l.refunded ? badge('REFUNDED') : ''}</td></tr>`)}</tbody></table></div>` : html`<p class="empty">Les revenus arrivent quand vous terminez un trajet.</p>`}`);
}
