import { api, badge, dialog, html, isoDay, money, onClick, onSubmit, partial, run, stars, when } from './core.js';

const save = (url, body, message, method = 'PUT') => (b) => run(b, () => api(url, { method, body }), message);

export async function users(main, _, __, reload) {
  const list = await api('/api/admin/users');
  main.innerHTML = String(html`<h1>Utilisateurs</h1><div class="scroll"><table><thead><tr><th>N°</th><th>Nom</th><th>Rôles</th><th>Université</th><th>Compte</th><th></th></tr></thead><tbody>
    ${list.map(u => html`<tr><td>${u.id}</td><td>${u.firstName} ${u.lastName}<br>${u.email}</td><td>${u.roles.map(r => ({ PASSENGER: 'Passager', DRIVER: 'Conducteur', ADMIN: 'Administrateur' })[r]).join(', ')}</td><td>${u.university || '–'}</td><td>${badge(u.status)}</td>
      <td class="actions"><button class="plain small" data-file="${u.id}" data-driver="${u.roles.includes('DRIVER') ? 1 : ''}">Dossier</button>
      ${u.roles.includes('ADMIN') ? '' : u.status === 'ACTIVE' ? html`<button class="danger small" data-status="DISABLED" data-id="${u.id}">Désactiver</button>` : html`<button class="small" data-status="ACTIVE" data-id="${u.id}">Réactiver</button>`}</td></tr>`)}</tbody></table></div>`);
  onClick(main, '[data-status]', async ({ id, status }, b) => { if (await save(`/api/admin/users/${id}/status`, { status }, status === 'ACTIVE' ? 'Compte réactivé.' : 'Compte désactivé.')(b)) reload(); });
  onClick(main, '[data-file]', async ({ file, driver }, b) => {
    const r = await run(b, () => Promise.all([api(`/api/admin/users/${file}/driver-file`), api(`/api/admin/users/${file}/payment-profile`), driver ? api(`/api/admin/drivers/${file}/reliability`) : null]));
    if (!r) return;
    const [d, p, f] = r;
    dialog(`${d.firstName} ${d.lastName}`, html`${partial([...new Set([...(d.unavailableSections || []), ...(p.unavailableSections || [])])])}<dl>
      <dt>Compte</dt><dd>${badge(d.status)}</dd><dt>Conducteur</dt><dd>${badge(d.verificationStatus)}, ${d.vehicleCount ?? '–'} véhicule(s)</dd>
      <dt>Dépensé</dt><dd>${money(p.totalSpent)}</dd><dt>Remboursé</dt><dd>${money(p.totalRefunded)}</dd>
      ${f ? html`<dt>Fiabilité</dt><dd>${badge(f.status)} ${f.score != null ? `${f.score} sur 100` : ''}</dd>${f.bookings ? html`<dt>Réservations</dt><dd>${f.bookings.completed} terminées, ${f.bookings.cancelled} annulées</dd>` : ''}
      ${f.feedback ? html`<dt>Avis</dt><dd>${stars(f.feedback)}, ${f.feedback.confirmedReports} signalement(s) confirmé(s)</dd>` : ''}` : ''}</dl>`);
  });
}

export async function verifications(main, _, params, reload) {
  const status = params.get('etat') || 'PENDING';
  const list = await api(`/api/admin/verifications?status=${status}`);
  main.innerHTML = String(html`<h1>Vérification des conducteurs</h1><p class="actions">${[['PENDING', 'En attente'], ['VERIFIED', 'Vérifiés'], ['REJECTED', 'Refusés']].map(([s, t]) => html`<a class="button small ${s === status ? '' : 'plain'}" href="#/admin/verifications?etat=${s}">${t}</a>`)}</p>
    ${list.length ? html`<div class="scroll"><table><thead><tr><th>Demande</th><th>Conducteur</th><th>Plaque</th><th>Reçue</th><th>État</th><th></th></tr></thead><tbody>${list.map(v => html`<tr><td>n° ${v.id}</td><td>n° ${v.driverId}</td><td>${v.plate}</td><td>${when(v.requestedAt)}</td><td>${badge(v.status)}</td><td><button class="small" data-open="${v.id}">Ouvrir</button></td></tr>`)}</tbody></table></div>` : html`<p class="empty">Aucune demande.</p>`}`);
  onClick(main, '[data-open]', async ({ open }, b) => {
    const f = await run(b, () => api(`/api/admin/verifications/${open}/file`));
    if (!f) return;
    const pending = f.request.status === 'PENDING';
    const box = dialog(`Demande n° ${open}`, html`${partial(f.unavailableSections)}<dl><dt>Conducteur</dt><dd>${f.driver?.fullName || `n° ${f.request.driverId}`}</dd><dt>Note</dt><dd>${stars(f.reputation)}</dd>
      <dt>Véhicule</dt><dd>${f.vehicle.brand} ${f.vehicle.model}, ${f.vehicle.plate}, ${f.vehicle.seats} places</dd></dl>
      ${f.documents.length ? f.documents.map(x => html`<button type="button" class="plain small" data-doc="${x.id}">Télécharger : ${{ DRIVER_LICENSE: 'permis', VEHICLE_REGISTRATION: 'carte grise', INSURANCE: 'assurance' }[x.type]}</button>`) : html`<p>Aucun document joint.</p>`}
      ${pending ? html`<label>Décision<select name="status"><option value="VERIFIED">Accepter</option><option value="REJECTED">Refuser</option></select></label><label>Commentaire<textarea name="adminComment" maxlength="1000"></textarea></label>` : html`<p>${f.request.adminComment}</p>`}`,
    pending ? async (d, button) => { const ok = await save(`/api/admin/verifications/${open}`, d, 'Décision enregistrée.')(button); if (ok) reload(); return ok; } : null, 'Enregistrer la décision');
    onClick(box, '[data-doc]', async ({ doc }, button) => {
      const file = await run(button, () => api(`/api/vehicles/documents/${doc}/file`, { blob: true }));
      if (!file) return;
      const link = document.createElement('a'); link.href = URL.createObjectURL(file); link.download = `document-${doc}.${{ 'application/pdf': 'pdf', 'image/png': 'png' }[file.type] || 'jpg'}`; link.click();
      setTimeout(() => URL.revokeObjectURL(link.href), 1000);
    });
  });
}

export async function reports(main, _, params, reload) {
  const status = params.get('etat') || 'OPEN';
  const list = await api(`/api/admin/reports?status=${status}`);
  main.innerHTML = String(html`<h1>Avis signalés</h1><p class="actions">${[['OPEN', 'À traiter'], ['ACCEPTED', 'Acceptés'], ['DISMISSED', 'Rejetés']].map(([s, t]) => html`<a class="button small ${s === status ? '' : 'plain'}" href="#/admin/signalements?etat=${s}">${t}</a>`)}</p>
    ${list.length ? html`<div class="scroll"><table><thead><tr><th>Signalement</th><th>Motif</th><th>Date</th><th>État</th><th></th></tr></thead><tbody>${list.map(r => html`<tr><td>n° ${r.id}</td><td>${r.reason}</td><td>${when(r.createdAt)}</td><td>${badge(r.status)}</td><td><button class="small" data-open="${r.id}">Ouvrir</button></td></tr>`)}</tbody></table></div>` : html`<p class="empty">Aucun signalement.</p>`}
    <h2>Avis d'un trajet</h2><form class="grid" id="summary"><label>Numéro du trajet<input type="number" name="ride" min="1" required></label><button>Voir la synthèse</button></form>`);
  onClick(main, '[data-open]', async ({ open }, b) => {
    const r = await run(b, () => api(`/api/admin/reports/${open}`));
    if (!r) return;
    const name = a => a?.found ? `${a.firstName} ${a.lastName}` : `n° ${a?.id ?? '–'}`;
    dialog(`Signalement n° ${open}`, html`<dl><dt>Avis</dt><dd>${r.review?.rating}/5, ${r.review?.comment || 'sans commentaire'}</dd><dt>Auteur</dt><dd>${name(r.author)}</dd><dt>Signalé par</dt><dd>${name(r.reporter)}</dd><dt>Motif</dt><dd>${r.reason}</dd><dt>Signalements confirmés</dt><dd>${r.confirmedCount}</dd></dl>
      ${r.status === 'OPEN' ? html`<label>Décision<select name="status"><option value="ACCEPTED">Accepter : masquer l'avis et avertir l'auteur</option><option value="DISMISSED">Rejeter : garder l'avis</option></select></label>` : ''}`,
    r.status === 'OPEN' ? async (d, button) => { const ok = await save(`/api/admin/reports/${open}`, d, 'Décision enregistrée.')(button); if (ok) reload(); return ok; } : null, 'Enregistrer la décision');
  });
  onSubmit(main, '#summary', async (d, b) => {
    const s = await run(b, () => api(`/api/admin/reviews/rides/${d.ride}/summary`));
    if (s) dialog(`Trajet n° ${d.ride}`, html`<p>${s.ride?.departureCity} – ${s.ride?.destinationCity}</p>${s.statistics ? html`<dl><dt>Avis reçus</dt><dd>${s.statistics.received} sur ${s.statistics.possible}</dd><dt>Avis manquants</dt><dd>${s.statistics.missing}</dd><dt>Note moyenne</dt><dd>${s.statistics.averageRating ?? '–'}</dd></dl>`
      : html`<p>${{ NOT_COMPLETED: "Le trajet n'est pas terminé.", NO_PARTICIPANTS: 'Aucun passager.' }[s.state] || 'Synthèse incomplète pour ce trajet.'}</p>`}`);
  });
}

export async function payments(main, _, params, reload) {
  const from = params.get('from') || isoDay(-30), to = params.get('to') || isoDay();
  const [r, list] = await Promise.all([api(`/api/admin/payments/report?from=${from}&to=${to}`), api('/api/payments')]);
  main.innerHTML = String(html`<h1>Paiements</h1><form class="grid search" id="period"><label>Du<input type="date" name="from" value="${from}" required></label><label>Au<input type="date" name="to" value="${to}" required></label><button>Afficher</button></form>${partial(r.unavailableSections)}
    <div class="columns"><section><h2>Bilan</h2><dl><dt>Paiements</dt><dd>${r.payments}</dd><dt>Encaissé</dt><dd>${money(r.collected)}</dd><dt>Remboursé</dt><dd>${money(r.refunded)}</dd><dt>Net</dt><dd>${money(r.net)}</dd></dl></section>
    <section><h2>Meilleurs clients</h2>${r.topPayers?.length ? html`<table><tbody>${r.topPayers.map(p => html`<tr><td>${p.name || `n° ${p.userId}`}</td><td class="num">${money(p.amount)}</td></tr>`)}</tbody></table>` : html`<p class="empty">Aucun.</p>`}</section>
    <section><h2>Trajets les plus rentables</h2>${r.topRides?.length ? html`<table><tbody>${r.topRides.map(p => html`<tr><td>${p.route || `n° ${p.rideId}`}</td><td class="num">${money(p.amount)}</td></tr>`)}</tbody></table>` : html`<p class="empty">Aucun.</p>`}</section></div>
    <h2>Tous les paiements</h2><div class="scroll"><table><thead><tr><th>N°</th><th>Date</th><th>Réservation</th><th>Payeur</th><th class="num">Montant</th><th>État</th><th></th></tr></thead><tbody>${[...list].reverse().map(p => html`<tr><td>${p.id}</td><td>${when(p.paymentDate)}</td><td>n° ${p.bookingId}</td><td>n° ${p.payerId}</td><td class="num">${money(p.amount)}</td><td>${badge(p.status === 'COMPLETED' ? 'PAID' : p.status)}</td>
      <td>${['COMPLETED', 'SUCCESS'].includes(p.status) ? html`<button class="danger small" data-refund="${p.id}">Rembourser</button>` : ''}</td></tr>`)}</tbody></table></div>`);
  onSubmit(main, '#period', d => { location.hash = `#/admin/paiements?from=${d.from}&to=${d.to}`; });
  onClick(main, '[data-refund]', ({ refund }) => dialog(`Rembourser le paiement n° ${refund}`, html`<p>Possible seulement si la réservation est annulée ou terminée.</p><label>Motif<input name="reason" maxlength="255" required></label>`, async (d, b) => {
    const ok = await save(`/api/admin/payments/${refund}/refund`, d, 'Paiement remboursé.', 'POST')(b); if (ok) reload(); return ok;
  }, 'Rembourser'));
}

export async function universities(main, _, __, reload) {
  const list = await api('/api/universities');
  const fields = (u = {}) => html`<label>Nom<input name="name" value="${u.name}" required></label><label>Ville<input name="city" value="${u.city}" required></label>`;
  main.innerHTML = String(html`<h1>Universités</h1><div class="scroll"><table><thead><tr><th>Nom</th><th>Ville</th><th></th></tr></thead><tbody>${list.map(u => html`<tr><td>${u.name}</td><td>${u.city}</td><td class="actions"><button class="plain small" data-edit="${u.id}">Modifier</button><button class="danger small" data-delete="${u.id}">Supprimer</button></td></tr>`)}</tbody></table></div>
    <h2>Ajouter une université</h2><form class="grid" id="add">${fields()}<button>Ajouter</button></form>`);
  onSubmit(main, '#add', async (d, b) => { if (await save('/api/universities', d, 'Université ajoutée.', 'POST')(b)) reload(); });
  onClick(main, '[data-edit]', ({ edit }) => dialog("Modifier l'université", fields(list.find(u => u.id === Number(edit))), async (d, b) => { const ok = await save(`/api/universities/${edit}`, d, 'Université modifiée.')(b); if (ok) reload(); return ok; }));
  onClick(main, '[data-delete]', async (d, b) => { if (await run(b, async () => { await api(`/api/universities/${d.delete}`, { method: 'DELETE' }); return true; }, 'Université supprimée.')) reload(); });
}
