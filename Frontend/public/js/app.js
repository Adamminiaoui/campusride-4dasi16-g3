import { api, html, onSubmit, run, session } from './core.js';
import * as passenger from './passenger.js';
import * as driver from './driver.js';
import * as admin from './admin.js';

async function login(main, _, params) {
  main.innerHTML = String(html`<h1>Se connecter</h1><form class="stack" id="login"><label>Email<input type="email" name="email" autocomplete="username" required></label>
    <label>Mot de passe<input type="password" name="password" autocomplete="current-password" required></label><button>Se connecter</button></form><p>Pas encore de compte ? <a href="#/inscription">Créer un compte</a></p>`);
  onSubmit(main, '#login', async (data, button) => {
    const user = await run(button, () => api('/api/auth/login', { method: 'POST', body: data }));
    if (!user) return;
    session.set(user);
    const back = params.get('retour');
    location.hash = back?.startsWith('/') ? `#${back}` : user.roles.includes('ADMIN') ? '#/admin/verifications' : '#/';
  });
}

async function register(main) {
  const list = await api('/api/universities');
  main.innerHTML = String(html`<h1>Créer un compte</h1><form class="stack" id="register"><label>Prénom<input name="firstName" maxlength="100" required></label><label>Nom<input name="lastName" maxlength="100" required></label>
    <label>Email<input type="email" name="email" maxlength="150" autocomplete="username" required></label><label>Mot de passe (8 caractères minimum)<input type="password" name="password" minlength="8" maxlength="72" autocomplete="new-password" required></label>
    <label>Université<select name="universityId" required>${list.map(u => html`<option value="${u.id}">${u.name}</option>`)}</select></label><label>Téléphone (facultatif)<input type="tel" name="phone" maxlength="20"></label><button>Créer mon compte</button></form>`);
  onSubmit(main, '#register', async (data, button) => {
    const ok = await run(button, () => api('/api/auth/register', { method: 'POST', body: { ...data, universityId: Number(data.universityId) } }), 'Compte créé. Connectez-vous.');
    if (ok) location.hash = '#/connexion';
  });
}

// motif, page, role requis (null = public, '' = connecte), partie du site, libelle du menu
const ROUTES = [
  [/^\/$/, passenger.search, null, 'passenger', 'Rechercher'],
  [/^\/trajet\/(\d+)$/, passenger.ride, null, 'passenger'],
  [/^\/connexion$/, login, null, 'passenger'],
  [/^\/inscription$/, register, null, 'passenger'],
  [/^\/conseils$/, passenger.advice, 'PASSENGER', 'passenger', 'Conseils'],
  [/^\/reservations$/, passenger.bookings, 'PASSENGER', 'passenger', 'Mes réservations'],
  [/^\/paiements$/, passenger.payments, 'PASSENGER', 'passenger', 'Mes paiements'],
  [/^\/conducteur\/vehicules$/, driver.vehicles, 'PASSENGER', 'driver', 'Mes véhicules'],
  [/^\/conducteur\/trajets$/, driver.rides, 'DRIVER', 'driver', 'Mes trajets'],
  [/^\/conducteur\/revenus$/, driver.earnings, 'DRIVER', 'driver', 'Mes revenus'],
  [/^\/compte$/, passenger.dashboard, 'PASSENGER', 'passenger'],
  [/^\/admin\/verifications$/, admin.verifications, 'ADMIN', 'admin', 'Vérifications'],
  [/^\/admin\/utilisateurs$/, admin.users, 'ADMIN', 'admin', 'Utilisateurs'],
  [/^\/admin\/signalements$/, admin.reports, 'ADMIN', 'admin', 'Signalements'],
  [/^\/admin\/paiements$/, admin.payments, 'ADMIN', 'admin', 'Paiements'],
  [/^\/admin\/universites$/, admin.universities, 'ADMIN', 'admin', 'Universités'],
];
const pathOf = pattern => pattern.source.replace(/^\^|\$$/g, '').replaceAll('\\/', '/');

function menu(current) {
  const nav = document.querySelector('#nav'), user = session.get();
  nav.innerHTML = String(html`${ROUTES.filter(r => r[4] && (r[2] === null || session.has(r[2]))).map(r => html`<a href="#${pathOf(r[0])}" ${pathOf(r[0]) === current ? html`aria-current="page"` : ''}>${r[4]}</a>`)}
    <span class="end">${user ? html`${session.has('PASSENGER') ? html`<a href="#/compte">Mon compte</a>` : ''}<button class="plain small" id="logout">Se déconnecter</button>` : html`<a href="#/connexion">Se connecter</a><a class="button small" href="#/inscription">Créer un compte</a>`}</span>`);
  nav.classList.remove('open');
  document.querySelector('#menu-button').setAttribute('aria-expanded', 'false');
  nav.querySelector('#logout')?.addEventListener('click', () => { session.set(null); location.hash === '#/' ? show() : location.hash = '#/'; });
}

let turn = 0;
async function show() {
  const [path, search = ''] = (location.hash.slice(1) || '/').split('?');
  const route = ROUTES.find(r => r[0].test(path));
  const mine = ++turn;
  menu(path);
  const old = document.querySelector('#main');
  // Nouvel element a chaque page : une reponse en retard n'ecrit jamais sur la page suivante.
  const main = old.cloneNode(false);
  main.innerHTML = '<p class="empty">Chargement…</p>';
  old.replaceWith(main);
  document.querySelectorAll('dialog').forEach(d => d.close());
  if (!route) { main.innerHTML = String(html`<h1>Page introuvable</h1><p><a href="#/">Revenir à la recherche</a></p>`); title(main); return; }
  document.body.dataset.area = route[3];
  if (route[2] !== null && !session.get()) { location.hash = `#/connexion?retour=${path}`; return; }
  if (route[2] && !session.has(route[2])) { main.innerHTML = String(html`<h1>Accès réservé</h1><p>Votre compte ne donne pas accès à cette page.</p>`); title(main); return; }
  try {
    await route[1](main, path.match(route[0]).slice(1), new URLSearchParams(search), show);
  } catch (error) {
    if (mine === turn) main.innerHTML = String(html`<h1>Page momentanément indisponible</h1><p class="notice error">${error.message}</p><button id="retry">Réessayer</button>`);
    main.querySelector('#retry')?.addEventListener('click', show);
  }
  title(main);
}

function title(main) {
  document.title = `${main.querySelector('h1')?.textContent || 'Trajet'} – CampusRide`;
}

document.querySelector('#menu-button').addEventListener('click', event => {
  event.target.setAttribute('aria-expanded', String(document.querySelector('#nav').classList.toggle('open')));
});
document.querySelector('.skip').addEventListener('click', event => { event.preventDefault(); document.querySelector('#main').focus(); });
window.addEventListener('hashchange', () => { show(); window.scrollTo(0, 0); });
show();
