# CARTATI, équipe A : commerçant et acquéreur

Dépôt de l'équipe A : `acquirer-service` (8082, base `acquirer_db`), `merchant-service` (8085, base `merchant_db`) et
l'application Angular `commercant-app` (boutique de démonstration, terminal simulé, espace commerçant).
`discovery-service` est une copie du socle, pour le développement local seulement. La gateway commune doit recevoir les routes
de `integration/gateway-routes.yml` (déjà présentes dans le dépôt du socle).

## État de vérification (à lire avant tout)
| Élément | Vérifié ? |
|---|---|
| `commercant-app` : `ng build` et 34 tests (Vitest) | **exécutés, passent** |
| Java des deux services : syntaxe (javac) | vérifiée |
| Java : compilation Maven, tests `*IT` (H2), Flyway, RabbitMQ, Docker, CI | **jamais exécutés** (Maven Central inaccessible là où le code a été écrit) |
| Appels réels vers le switch de l'équipe B | **jamais essayés** : le contrat `switch-internal.openapi.yaml` est une proposition à valider avec B |

Première commande à lancer : `mvn -B verify`. Attendez-vous à quelques erreurs de compilation ou de test à corriger.

## Ce qui est fait
* **acquirer-service** : création de paiement (en ligne, terminal, portefeuille) avec idempotence (clé = identifiant de transaction),
  OTP, capture, annulation, remboursement partiel/total (cumul limité, verrou), paiement sans réponse reste `EN_ATTENTE`
  (relance automatique, jamais accepté par défaut), réponse perdue retrouvée par `GET`, événements `payment.status-changed`
  via une table « outbox » vers RabbitMQ.
* **merchant-service** : lit les événements (ignore doublons et anciens), liste filtrable, détail, encaisser/annuler/rembourser
  (délégué à l'acquéreur), relevé journalier.
* **commercant-app** : voir `commercant-app/README.md`.

## Règles respectées
Montants en centimes entiers ; aucun numéro complet / CVV / OTP dans les journaux ni en base (numéro masqué, empreinte HMAC) ;
secrets uniquement par variables d'environnement (`.env.example`) ; `/internal/**` protégé par `X-Internal-Token` et jamais routé ;
un seul essai d'OTP (à valider avec les autres équipes) ; refus = HTTP 200 + `REFUSEE`.

## Lancer
`cp .env.example .env`, remplir, puis `docker compose up -d --build`. `JWT_SECRET` et `INTERNAL_API_TOKEN` doivent être les mêmes
que ceux des autres équipes. Sans `switch-service`, les paiements ne peuvent pas être autorisés.
Si le volume PostgreSQL existe déjà, créez `merchant_db` à la main : `docker compose exec postgres createdb -U <DB_USERNAME> merchant_db`.

## Limites connues
* Le commerçant est identifié par son JWT (`sub`) ; la boutique démo appelle l'acquéreur avec ce jeton (simplification).
* Portefeuille : le terminal envoie le jeton du QR code (`walletToken`) ; le jeton est réutilisable (pas de cryptogramme à usage unique), voir `contrats/README.md`. La lecture du QR est simulée par un champ de collage.
* Pas de traçage Zipkin ni de Prometheus/Grafana.

## CI/CD
Voir `CICD.md` : `ci.yml` (tests et construction des images à chaque pull request) et `cd.yml` (publication des images et déploiement quand la CI est verte). Un `Dockerfile` par service, dans son dossier.
