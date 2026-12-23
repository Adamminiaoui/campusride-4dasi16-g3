# Frontend

Un seul site pour les passagers, les conducteurs et les administrateurs : HTML, CSS et JavaScript sans framework, servi par nginx dans son propre conteneur. Il s'ouvre par la Gateway : **http://localhost:8089**.

- `public/js/core.js` : session, appels à la Gateway, éléments communs
- `public/js/passenger.js`, `driver.js`, `admin.js` : les pages de chaque rôle
- `public/js/app.js` : menu selon le rôle, connexion, navigation

Le site n'appelle que des chemins relatifs `/api/...`. En bas de page, « Derniers appels à la Gateway » montre quelle instance a répondu.
