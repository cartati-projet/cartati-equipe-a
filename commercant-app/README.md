# Espace commerçant (Angular) — Équipe A

Application web responsive du commerçant : boutique de démonstration avec page de paiement, terminal simulé (carte ou portefeuille mobile), liste des transactions avec encaissement / annulation / remboursement, relevé journalier. Angular 22, composants autonomes, signaux, formulaires réactifs, sans bibliothèque d'UI.

## Lancer
```bash
npm ci
npm start            # http://localhost:4200 ; /api est relayé vers la passerelle http://localhost:8080
npm test             # Vitest + jsdom (34 tests)
npm run build        # production -> dist/
```
Avec Docker : voir le `docker-compose.yml` à la racine du dépôt (nginx relaie `/api/` vers `gateway-service`).

Connexion avec un compte de rôle **MERCHANT** (créé par un agent via le user-service).

## Écrans
| Route | Contenu |
|---|---|
| `/login`, `/change-password` | connexion et changement du mot de passe provisoire |
| `/transactions` | liste filtrable (dates, statut), détail, **encaisser**, **annuler**, **rembourser** (total ou partiel) |
| `/releve` | relevé journalier : nombre par statut, encaissé, remboursé, net |
| `/terminal` | terminal : montant, carte ou portefeuille (QR simulé), code OTP si demandé |
| `/boutique` | boutique fictive : panier, paiement en ligne avec code OTP |

## Règles respectées
- Montants en **centimes entiers** partout (aucun flottant).
- Un paiement sans réponse reste **« en attente »**, jamais « accepté » : la page interroge l'acquéreur toutes les 3 s pendant 60 s.
- **Idempotence** : une clé `Idempotency-Key` (UUID) par tentative de paiement, réutilisée si l'on renvoie la même demande après une coupure ; même principe pour un remboursement (même transaction + même montant = même clé).
- Numéro de carte et CVV : gardés seulement le temps de la demande, effacés dès qu'un résultat est connu ; jamais dans l'URL, le stockage ou les logs ; formulaire vidé à l'envoi. Contrôle de Luhn et de la date d'expiration avant envoi.
- Jeton JWT en `sessionStorage`, envoyé uniquement vers `/api/`. Rôle `MERCHANT` seul accepté (le vrai contrôle reste côté serveur).
- nginx : CSP stricte, `X-Frame-Options: DENY`, conteneur non-root.

## Limites connues
- Non testée contre le vrai backend (le backend Java n'a pas pu être compilé dans l'environnement de rédaction) : les chemins et formes JSON suivent `/api/acquirer/**` et `/api/merchant/**`, à vérifier au premier lancement.
- La boutique et le terminal utilisent le jeton du commerçant connecté (simplification de démonstration : une vraie boutique appellerait l'acquéreur depuis son serveur).
- Le mode portefeuille simule le QR code par la saisie de la carte.
