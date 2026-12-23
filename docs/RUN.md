# Lancement

## En cinq commandes

```powershell
git clone https://github.com/Adamminiaoui/campusride-4dasi16-g3.git
cd campusride-4dasi16-g3
.\scripts\init-env.ps1
cd Backend
docker compose up -d --build
```

`init-env` crée `Backend/.env` avec des secrets aléatoires. Il ne remplace jamais un fichier existant, et ce fichier n'est jamais versionné.

Le premier lancement télécharge les images et compile les services. Ensuite, un démarrage à froid prend environ deux minutes. L'ordre est imposé par les contrôles de santé : bases, RabbitMQ et Eureka, puis Keycloak, puis les services, puis la Gateway. Le conteneur `demo-data` crée des trajets, des réservations et des avis, puis s'arrête : c'est normal.

## Commandes utiles (depuis `Backend`)

| Commande | Effet |
| --- | --- |
| `docker compose ps -a` | État de chaque conteneur |
| `docker compose logs -f booking-service-1` | Journal d'un service |
| `docker compose stop` / `docker compose start` | Arrêter, relancer ; données gardées |
| `docker compose down` | Supprimer les conteneurs ; données gardées dans les volumes |
| `docker compose down -v` | **Tout effacer**, y compris les données |

## Voir le load balancing

Ouvrir plusieurs fois http://localhost:8089/api/reviews/hello : 8086 et 8087 alternent (round robin). Avec http://localhost:8089/api/bookings/hello, l'ordre entre 8094 et 8096 est aléatoire.

## Machine limitée

Dans `.env` : `COMPOSE_PROFILES=` (vide), `EUREKA_PEERED=false`, `EUREKA_URLS=http://eureka-1:8761/eureka/`. Une seule copie de chaque service démarre. **Non vérifié** dans cette configuration.

## Lancer avec les images de Docker Hub (sans compiler)

Les dix images sont publiques : https://hub.docker.com/u/adamminiaoui (`campusride-*`, étiquettes `1.0.0` et `latest`).

```powershell
git clone https://github.com/Adamminiaoui/campusride-4dasi16-g3.git
cd campusride-4dasi16-g3
powershell -ExecutionPolicy Bypass -File .\scripts\init-env.ps1
cd Backend
(Get-Content .env) -replace '^DOCKERHUB_USER=.*','DOCKERHUB_USER=adamminiaoui' | Set-Content .env
docker compose pull
docker compose up -d
```

Après une modification du code, il faut reconstruire : `docker compose up -d --build`.

## Publier les images sur Docker Hub

Après `docker login`, depuis la racine :

```powershell
.\scripts\push-images.ps1 -User <utilisateur-dockerhub>
```



## En cas de problème

| Symptôme | Solution |
| --- | --- |
| « lancer scripts/init-env » | Le fichier `Backend/.env` manque |
| Port déjà utilisé | Arrêter le programme qui occupe 8089, 8180, 8761, 8762 ou 15672 |
| 503 juste après le démarrage | Attendre quelques secondes que les services apparaissent dans Eureka |
| Mot de passe refusé après un changement de `.env` | Les bases gardent l'ancien : `docker compose down -v`, qui efface les données |
