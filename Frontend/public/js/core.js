// Appels a la Gateway, session et outils d'affichage communs a toutes les pages.
const KEY = 'campusride.session';
const calls = [];

export const session = {
  get() { try { return JSON.parse(sessionStorage.getItem(KEY)); } catch { return null; } },
  set(value) { value ? sessionStorage.setItem(KEY, JSON.stringify(value)) : sessionStorage.removeItem(KEY); },
  has(role) { return !!this.get()?.roles.includes(role); },
};

/** Tous les appels partent vers la meme origine (la Gateway, port 8089). */
export async function api(path, { method = 'GET', body, blob = false } = {}) {
  const token = session.get()?.token;
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body && !(body instanceof FormData)) headers['Content-Type'] = 'application/json';
  let response;
  try {
    response = await fetch(path, { method, headers, body: body && !(body instanceof FormData) ? JSON.stringify(body) : body });
  } catch {
    throw new Error('La plateforme ne répond pas. Vérifiez votre connexion, puis réessayez.');
  }
  calls.unshift([`${method} ${path}`, response.status, response.headers.get('X-Instance') || response.headers.get('X-Fallback') || '']);
  calls.length = Math.min(calls.length, 12);
  document.querySelector('#trace tbody').innerHTML = calls.map(c => String(html`<tr><td>${c[0]}</td><td>${c[1]}</td><td>${c[2]}</td></tr>`)).join('');
  if (response.status === 401 && token) {
    session.set(null);
    location.hash = '#/connexion';
    throw new Error('Votre session a expiré. Connectez-vous de nouveau.');
  }
  if (!response.ok) {
    const error = await response.json().catch(() => ({}));
    const failure = new Error(error.message || `L'opération a échoué (code ${response.status}).`);
    failure.status = response.status;
    throw failure;
  }
  if (blob) return response.blob();
  const text = await response.text();
  return text ? JSON.parse(text) : null;
}

/** Tout ce qui est insere est echappe, sauf un autre fragment html`...`. */
class Fragment { constructor(text) { this.text = text; } toString() { return this.text; } }
const escape = v => String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
const render = v => v instanceof Fragment ? v.text : Array.isArray(v) ? v.map(render).join('') : v === false ? '' : escape(v);
export const html = (parts, ...values) => new Fragment(parts.reduce((out, part, i) => out + render(values[i - 1]) + part));

export function toast(message, error = false) {
  const box = document.querySelector('#toast');
  box.textContent = message;
  box.className = error ? 'show error' : 'show';
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => { box.className = ''; }, error ? 8000 : 4500);
}

export const money = v => v == null ? '–' : `${Number(v).toLocaleString('fr-FR', { minimumFractionDigits: 0, maximumFractionDigits: 3 })} DT`;
export const day = v => v ? new Date(v).toLocaleDateString('fr-FR', { weekday: 'short', day: 'numeric', month: 'short' }) : '–';
export const hour = v => v ? new Date(v).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }) : '–';
export const when = v => v ? `${day(v)} à ${hour(v)}` : '–';
export const isoDay = (offset = 0) => { const d = new Date(); d.setDate(d.getDate() + offset); d.setMinutes(d.getMinutes() - d.getTimezoneOffset()); return d.toISOString().slice(0, 10); };
export const stars = r => r && r.reviewCount ? `${Number(r.averageRating).toLocaleString('fr-FR')}/5 (${r.reviewCount} avis)` : 'Pas encore noté';

const LABELS = {
  PENDING: ['En attente', 'wait'], CONFIRMED: ['Confirmée', 'good'], CANCELLED: ['Annulé', 'bad'], COMPLETED: ['Terminé', ''],
  PUBLISHED: ['Publié', 'good'], FULL: ['Complet', 'wait'], VERIFIED: ['Vérifié', 'good'], REJECTED: ['Refusé', 'bad'],
  ACTIVE: ['Actif', 'good'], DISABLED: ['Désactivé', 'bad'], OPEN: ['À traiter', 'wait'], ACCEPTED: ['Accepté', 'good'], DISMISSED: ['Rejeté', ''],
  SUCCESS: ['Payé', 'good'], PAID: ['Payé', 'good'], REFUNDED: ['Remboursé', 'wait'], FAILED: ['Refusé', 'bad'], NONE: ['Aucun dossier', ''],
  FIABLE: ['Fiable', 'good'], A_SURVEILLER: ['À surveiller', 'wait'], NON_ELIGIBLE: ['Non éligible', 'bad'], INCOMPLET: ['Données incomplètes', ''],
};
export const badge = (s, label) => { const [text, kind] = LABELS[s] || [s || '–', '']; return html`<span class="badge ${kind}">${label || text}</span>`; };

const SECTIONS = { review: 'les avis', user: 'les profils', payment: 'les paiements', booking: 'les réservations', ride: 'les trajets', vehicle: 'les véhicules' };
/** Reponse partielle : dire ce qui manque au lieu de l'afficher comme vide. */
export const partial = list => list?.length ? html`<p class="notice">Informations momentanément indisponibles : ${list.map(s => SECTIONS[s.replace(/-(driver-)?service$/, '')] || s).join(', ')}. Le reste de la page est à jour.</p>` : '';

export const sign = (ride, { extra = '', link = true } = {}) => {
  const off = ['CANCELLED', 'COMPLETED'].includes(ride.status);
  const inside = html`<time datetime="${ride.departureTime}">${hour(ride.departureTime)}<small>${day(ride.departureTime)}</small></time>
    <div class="towns"><span>${ride.departureCity}</span><span>${ride.destinationCity}</span></div>
    <div class="price">${money(ride.pricePerSeat)}<small>${extra || (off ? (ride.status === 'CANCELLED' ? 'Annulé' : 'Terminé') : ride.availableSeats ? `${ride.availableSeats} place${ride.availableSeats > 1 ? 's' : ''}` : 'Complet')}</small></div>`;
  return link ? html`<a class="sign ${off ? 'off' : ''}" href="#/trajet/${ride.id}">${inside}</a>` : html`<div class="sign ${off ? 'off' : ''}">${inside}</div>`;
};

/** Une action : bouton bloque pendant l'appel, puis message, puis page a jour. */
export async function run(button, action, done) {
  if (button) button.disabled = true;
  try {
    const result = await action();
    if (done) toast(typeof done === 'function' ? done(result) : done);
    return result;
  } catch (error) {
    toast(error.message, true);
    return undefined;
  } finally {
    if (button) button.disabled = false;
  }
}

export const values = form => Object.fromEntries([...new FormData(form)].filter(([, v]) => v !== ''));
export function onSubmit(root, selector, handler) {
  root.querySelector(selector)?.addEventListener('submit', event => { event.preventDefault(); handler(values(event.target), event.submitter, event.target); });
}
export function onClick(root, selector, handler) {
  root.querySelectorAll(selector).forEach(b => b.addEventListener('click', () => handler(b.dataset, b)));
}

/** Fenetre avec formulaire ; onSave renvoie true pour la fermer. */
export function dialog(title, content, onSave, saveLabel = 'Enregistrer') {
  const box = document.createElement('dialog');
  box.innerHTML = String(html`<h2>${title}</h2><form class="stack">${content}<div class="actions">${onSave ? html`<button>${saveLabel}</button>` : ''}<button type="button" class="plain" data-close>Fermer</button></div></form>`);
  box.addEventListener('close', () => box.remove());
  box.querySelector('[data-close]').addEventListener('click', () => box.close());
  onSubmit(box, 'form', async (data, button) => { if (onSave && await onSave(data, button)) box.close(); });
  document.body.append(box);
  box.showModal();
  return box;
}

let cityList;
export const cities = async () => cityList ||= await api('/api/cities');
export const cityOptions = (list, selected, empty) => html`${empty ? html`<option value="">${empty}</option>` : ''}${list.map(c => html`<option value="${c.id}" ${Number(selected) === c.id ? html`selected` : ''}>${c.name}</option>`)}`;
