# Simulation du workflow de validation des virements

Étude de cas : un circuit de validation des virements sortants pour une banque fictive de la zone UEMOA (**Banque Kora**, montants en XOF).
Le projet montre comment empêcher qu'un virement sorte sans contrôle, sans double validation quand elle est requise, et sans double débit.

> Projet de démonstration. Tous les noms, comptes, seuils et listes de sanctions sont fictifs.

<img width="2062" height="1790" alt="Screenshot 2026-12-02 at 14 26 42" src="https://github.com/user-attachments/assets/0101ea7c-95dc-41f6-bc17-513580b4ad8c" />

---

## Sommaire

- [Objectifs](#objectifs)
- [Fonctionnement](#fonctionnement)
- [Architecture](#architecture)
- [Stack technique](#stack-technique)
- [Structure du projet](#structure-du-projet)
- [Démarrage rapide](#démarrage-rapide)
- [Scénarios de simulation](#scénarios-de-simulation)
- [Indicateurs](#indicateurs)
- [Restitution](#restitution)
- [Feuille de route](#feuille-de-route)

---

## Objectifs

1. **Aucun virement ne sort sans contrôle** : chaque opération suit une machine à états stricte.
2. **Les quatre yeux sont respectés** : au-delà d'un seuil, le validateur est toujours différent de l'initiateur.
3. **Aucun double débit** : l'idempotence et la réservation des fonds tiennent sous concurrence et en cas de timeout.
4. **Le traitement automatique reste majoritaire** : au moins 80 % des virements passent sans intervention humaine.

## Fonctionnement

### Machine à états

```text
DRAFT ──→ SUBMITTED ──→ PENDING_APPROVAL ──→ APPROVED ──→ PROCESSING ──→ SETTLED
  │           │  └────────── (automatique) ──────↗              ├──────→ FAILED   (extourne transit → client)
  │           │                 │                               └──────→ UNKNOWN  (résolu par réconciliation)
  │           └──→ REJECTED ←───┤
  └──────────────→ CANCELLED ←──┘
```

Dix états, dont quatre finaux (`SETTLED`, `FAILED`, `REJECTED`, `CANCELLED`).
Toute transition absente du schéma est refusée et journalisée.
La table complète des transitions est dans [`docs/state-machine.md`](docs/state-machine.md).

### Règles d'approbation

| Montant / risque                                 | Validation              |
| ------------------------------------------------ | ----------------------- |
| < 500 000 XOF, aucun signal                      | Automatique             |
| 500 000 à 5 000 000 XOF, ou nouveau bénéficiaire | 1 checker (N1)          |
| ≥ 5 000 000 XOF                                  | 2 checkers (N1 puis N2) |
| Alerte sanctions ou fraude                       | Revue conformité        |

Les seuils se règlent dans `application.yml`. Le niveau requis est le plus exigeant des critères applicables.
Un virement soumis n'est plus modifiable : pour le corriger, on l'annule et on en crée un autre.

## Architecture

Un **monolithe modulaire**, découpé en cinq contextes métier (DDD) avec Spring Modulith.
Les modules communiquent par leur API publique ou par des événements de domaine. Le registre de publication d'événements sert d'outbox.

| Module       | Rôle                                                               | Agrégats                          |
| ------------ | ------------------------------------------------------------------ | --------------------------------- |
| `transfer`   | Cycle de vie du virement, machine à états, idempotence             | `Transfer`                        |
| `screening`  | Format, solde, plafonds, filtrage sanctions                        | `ScreeningCase`                   |
| `approval`   | Matrice d'approbation, séparation des tâches                       | `ApprovalRequest`                 |
| `ledger`     | Partie double, holds, solde disponible                             | `Account`, `Hold`, `JournalEntry` |
| `settlement` | Ordres de paiement, couche anti-corruption du rail, réconciliation | `PaymentOrder`                    |

Chaîne d'événements d'un virement :

```text
TransferSubmitted → ScreeningCompleted ─┬→ FundsReserved                 (ledger : hold posé)
                                        └→ ApprovalDecided | ApprovalRequired
  → TransferApproved (fonds réservés ET approbation finale)
  → PaymentOrderSent (capture : client → transit)
  → PaymentSettled | PaymentFailed | PaymentUnknown
```

Les fonds sont réservés dès la fin des contrôles, avant toute attente de validation humaine.
Les décisions de conception sont consignées dans [`docs/adr/`](docs/adr/README.md).

Seuls les acteurs (clients, validateurs) et le rail de paiement sont simulés, en dehors du monolithe.

## Stack technique

| Couche          | Choix                                                      |
| --------------- | ---------------------------------------------------------- |
| Back-end        | Java 25, Spring Boot 4.2, Spring Modulith, Spring Data JPA |
| Base de données | PostgreSQL, migrations Flyway (un schéma par module)       |
| Front-end       | React 19, TypeScript, Vite, TanStack Query                 |
| Tests           | JUnit 5, Testcontainers, ArchUnit                          |
| Exécution       | Docker Compose                                             |

## Structure du projet

```text
.
├── backend/
│   └── src/main/java/sn/kora/transfers/
│       ├── shared/        # Money (XOF), identifiants, DomainEvent
│       ├── events/        # contrat : événements échangés entre modules
│       ├── platform/      # sécurité, erreurs HTTP
│       ├── simulation/    # données de démonstration, API de population pour le test de charge
│       ├── transfer/      # domain/ application/ infrastructure/ web/
│       ├── screening/
│       ├── approval/
│       ├── ledger/
│       ├── settlement/
│       └── reporting/     # tableau de bord : agrégats lus module par module
├── frontend/              # back-office React (Vite, TanStack Query, Tailwind)
│   └── src/
│       ├── app/           # routage, client OpenAPI, auth Basic
│       ├── features/      # transfers, approvals, compliance, operations, dashboard
│       └── shared/        # formatage XOF, badges, ProblemDetail
├── rail-simulator/        # simulateur du rail de paiement
├── load-tests/            # générateur de trafic, validateurs simulés, audit et rapport
├── docs/                  # étude de cas, schémas, ADR
└── docker-compose.yml
```

## Démarrage rapide

### Prérequis

- Docker et Docker Compose
- Java 25 et Node.js 22+ (pour le développement local)

### Lancer l'ensemble

```bash
git clone <url-du-depot>
cd simulation-validation-virements
docker compose up -d --build
# si le port 5432 est déjà pris : POSTGRES_PORT=55432 docker compose up -d --build
```

| Service            | URL                                       |
| ------------------ | ----------------------------------------- |
| Back-office        | http://localhost:5173                     |
| API                | http://localhost:8080                     |
| OpenAPI            | http://localhost:8080/v3/api-docs         |
| Simulateur de rail | http://localhost:8090 (`/payments/stats`) |

Le back-office React (Vite, TanStack Query) s'authentifie en HTTP Basic comme l'API. Les écrans suivent
les rôles : makers (virements, bénéficiaires), checkers (file N1/N2), conformité, opérations
(réconciliation). Le client TypeScript est généré depuis `/v3/api-docs` (`npm run api:types` dans
`frontend/`).

### Lancer les tests

```bash
cd backend && ./mvnw verify          # unitaires, scénarios 1 à 10 de bout en bout, modules, ArchUnit
cd rail-simulator && ./mvnw verify   # contrat et règles du simulateur
cd frontend && npm test              # Vitest
cd frontend && npm run e2e           # Playwright (API déjà démarrée sur :8080)
```

Les tests d'intégration démarrent PostgreSQL avec Testcontainers : Docker doit tourner. Le rail y est
simulé en mémoire, avec le même contrat que `rail-simulator`.

### Lancer l'API et le front hors Docker

```bash
docker compose up -d postgres rail-simulator
cd backend && ./mvnw spring-boot:run
# autre terminal, Node 22+ (voir frontend/.nvmrc) :
cd frontend && npm install && npm run dev
```

### Simulateur de rail

Le simulateur déduplique les ordres par `orderId` et ne règle jamais deux fois le même ordre. Par défaut,
3 % des ordres sont rejetés, 1 % répondent après le timeout et 0,2 % sont perdus (variables `RAIL_*` dans
`docker-compose.yml`, `RAIL_SEED` pour rejouer un tirage). Certaines destinations de bénéficiaire
déclenchent un comportement déterministe :

| La destination contient | Comportement du rail                         | Résultat côté banque                                      |
| ----------------------- | -------------------------------------------- | --------------------------------------------------------- |
| `CLOSED`                | rejet `ACCOUNT_CLOSED`                       | `FAILED`, fonds extournés (scénario 10)                   |
| `SLOW`                  | réglé, mais réponse après le timeout de 30 s | `UNKNOWN`, puis `SETTLED` par réconciliation (scénario 9) |
| `LOST`                  | ordre jamais enregistré                      | `UNKNOWN`, puis `FAILED` (`NOT_RECEIVED_BY_RAIL`)         |

Au premier démarrage, des comptes et bénéficiaires fictifs sont créés (désactivable avec
`KORA_DEMO_DATA=false`). Tous les utilisateurs ont le mot de passe `kora` :

| Utilisateur | Rôle                       | Usage                                         |
| ----------- | -------------------------- | --------------------------------------------- |
| `aissatou`  | `MAKER`                    | cliente, comptes `SN-KORA-000123` et `000124` |
| `kofi`      | `MAKER`                    | client, compte `SN-KORA-000200`               |
| `moussa`    | `CHECKER_N1`               | validation de niveau 1                        |
| `fatou`     | `CHECKER_N1`, `CHECKER_N2` | validation de niveau 1 ou 2                   |
| `ibrahima`  | `COMPLIANCE`               | revue des alertes sanctions et fraude         |
| `mamadou`   | `OPERATIONS`               | ordres de paiement, réconciliation            |

### Exemple : soumettre un virement

```bash
# Bénéficiaires d'Aïssatou
curl -u aissatou:kora http://localhost:8080/api/beneficiaries

curl -u aissatou:kora -X POST http://localhost:8080/api/transfers \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: 7f3c2a10-0001" \
  -d '{
        "debtorAccount": "SN-KORA-000123",
        "beneficiaryId": "<id renvoyé ci-dessus>",
        "amountXof": 150000,
        "channel": "INTERBANK"
      }'
```

Principaux points d'entrée :

| Méthode et chemin                                                          | Qui                  |
| -------------------------------------------------------------------------- | -------------------- |
| `POST /api/transfers` (`submit: false` = brouillon)                        | maker                |
| `POST /api/transfers/{id}/submit`, `/cancel`                               | maker du virement    |
| `GET /api/transfers/{id}` (avec la piste d'audit)                          | maker ou personnel   |
| `GET /api/approvals?status=PENDING`                                        | checkers, conformité |
| `POST /api/approvals/{transferId}/approve`, `/reject`                      | checkers             |
| `GET /api/compliance/cases?status=IN_REVIEW`                               | conformité           |
| `POST /api/compliance/cases/{transferId}/clear`, `/reject`                 | conformité           |
| `GET /api/settlement/orders?status=UNKNOWN`, `/orders/{transferId}`        | opérations           |
| `POST /api/settlement/reconciliation` (aussi automatique, toutes les 30 s) | opérations           |

Les refus métier sont renvoyés au format `ProblemDetail` (RFC 9457) avec un champ `code` stable,
par exemple `SELF_APPROVAL` (403) ou `ILLEGAL_TRANSITION` (409).

## Scénarios de simulation

| #   | Scénario                           | Résultat attendu                   |
| --- | ---------------------------------- | ---------------------------------- |
| 1   | Virement courant (150 000 XOF)     | Approbation automatique, SETTLED   |
| 2   | Validation N1 (2 000 000 XOF)      | Approuvé par un checker, SETTLED   |
| 3   | Double validation (12 000 000 XOF) | N1 puis N2, SETTLED                |
| 4   | Auto-approbation                   | Refusée et journalisée             |
| 5   | Solde insuffisant                  | REJECTED, aucun hold               |
| 6   | Plafond journalier dépassé         | REJECTED                           |
| 7   | Alerte sanctions                   | Revue conformité, rejet            |
| 8   | Double soumission (même clé)       | Un seul virement                   |
| 9   | Timeout du rail                    | UNKNOWN, résolu par réconciliation |
| 10  | Rejet au règlement                 | FAILED, hold capturé puis extourné |

Les 10 scénarios sont automatisés dans `WorkflowScenarioTests` et `SettlementScenarioTests`.

### Test de charge

Le projet `load-tests/` crée sa population (400 comptes, bénéficiaires connus et homonymes de la liste
de sanctions) via l'API de simulation, envoie le trafic avec 7 % de renvois sous la même clé
d'idempotence, fait tourner des validateurs simulés (checkers N1 et N2, analyste conformité, makers qui
tentent de valider leurs propres virements), attend que chaque virement atteigne un état final, puis
audite la base. Le rapport Markdown est écrit dans `load-tests/reports/`, et le code de sortie vaut 1 si
une cible n'est pas atteinte.

```bash
docker compose up -d --build
docker compose --profile load run --rm load-tests
# variables : TRANSFERS (10000), CONCURRENCY (32), SEED (42)
```

L'API de simulation (`/api/simulation/**`, rôle `OPERATIONS`) n'est active qu'avec
`KORA_SIMULATION_API=true`, ce que fait `docker-compose.yml`.

Les indicateurs sont recalculés depuis la base, sans faire confiance aux compteurs du générateur :
transitions comparées à la table autorisée, chaîne de transitions de chaque virement, écritures et holds
du ledger attendus pour chaque état final, solde de chaque compte rapproché des virements réglés, compte
de transit rapproché des ordres ouverts, montant réglé rapproché des statistiques du rail.

## Indicateurs

Le run de 10 000 virements (`load-20261201-225025`, graine 42) atteint les cibles : 0 transition interdite, 0 auto-approbation, 0 écart de réconciliation, 84,9 % de traitement automatique, délai médian 0,87 s. Le [rapport de simulation](docs/rapport-simulation.md) détaille les contrôles d'intégrité, les volumes et les trois corrections (BCrypt à chaque requête Basic, index des publications Modulith, lecture de la file d'approbation).

## Restitution

- [Rapport de simulation](docs/rapport-simulation.md) : indicateurs, contrôles d'intégrité, anomalies et corrections.
- Tableau de bord du back-office (`GET /api/dashboard`) : volumes par état, file d'approbation, alertes, ordres `UNKNOWN` et indicateurs calculés dans chaque schéma.
- Article : [français](docs/blog/workflow-virements.fr.md), [anglais](docs/blog/workflow-virements.en.md).

## Feuille de route

- [x] Socle : monolithe modulaire, module `ledger`
- [x] Workflow : modules `transfer`, `screening`, `approval`, API REST
- [x] Exécution : module `settlement`, simulateur de rail, réconciliation, scénarios 1 à 10 automatisés
- [x] Back-office React : virements, file d'approbation, revue conformité, opérations
- [x] Simulation : test de charge de 10 000 virements, collecte des indicateurs
- [x] Restitution : rapport, tableau de bord, article de blog

## Licence

MIT
