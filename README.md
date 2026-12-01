# Simulation du workflow de validation des virements

Étude de cas : un circuit de validation des virements sortants pour une banque fictive de la zone UEMOA (**Banque Kora**, montants en XOF).
Le projet montre comment empêcher qu'un virement sorte sans contrôle, sans double validation quand elle est requise, et sans double débit.

> Projet de démonstration. Tous les noms, comptes, seuils et listes de sanctions sont fictifs.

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
│       ├── simulation/    # données de démonstration
│       ├── transfer/      # domain/ application/ infrastructure/ web/
│       ├── screening/
│       ├── approval/
│       ├── ledger/
│       └── settlement/
├── frontend/
│   └── src/
│       ├── app/           # routage, client API (OpenAPI), auth
│       ├── features/      # transfers, approvals, compliance, dashboard
│       └── shared/        # composants UI, formatage XOF
├── rail-simulator/        # simulateur du rail de paiement
├── load-tests/            # générateur de scénarios et validateurs simulés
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
docker compose up -d
```

| Service               | URL                                   |
| --------------------- | ------------------------------------- |
| API                   | http://localhost:8080                 |
| Documentation OpenAPI | http://localhost:8080/swagger-ui.html |
| Back-office           | http://localhost:5173                 |
| Simulateur de rail    | http://localhost:8090                 |

### Lancer les tests

```bash
cd backend
./mvnw verify          # tests unitaires, d'intégration et vérification des modules
```

Les tests d'intégration démarrent PostgreSQL avec Testcontainers : Docker doit tourner.

> État actuel : l'API du workflow (création, contrôles, approbation, conformité) tourne, jusqu'à l'état
> `APPROVED` avec les fonds réservés. Le règlement (`settlement`), le simulateur de rail et le back-office
> arrivent avec les étapes suivantes de la feuille de route.

Lancer l'API en local :

```bash
docker compose up -d postgres
cd backend && ./mvnw spring-boot:run
```

Au premier démarrage, des comptes et bénéficiaires fictifs sont créés (désactivable avec
`KORA_DEMO_DATA=false`). Tous les utilisateurs ont le mot de passe `kora` :

| Utilisateur | Rôle                     | Usage                                       |
| ----------- | ------------------------ | ------------------------------------------- |
| `aissatou`  | `MAKER`                  | cliente, comptes `SN-KORA-000123` et `000124` |
| `kofi`      | `MAKER`                  | client, compte `SN-KORA-000200`             |
| `moussa`    | `CHECKER_N1`             | validation de niveau 1                      |
| `fatou`     | `CHECKER_N1`, `CHECKER_N2` | validation de niveau 1 ou 2               |
| `ibrahima`  | `COMPLIANCE`             | revue des alertes sanctions et fraude       |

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

| Méthode et chemin                                   | Qui                 |
| --------------------------------------------------- | ------------------- |
| `POST /api/transfers` (`submit: false` = brouillon) | maker               |
| `POST /api/transfers/{id}/submit`, `/cancel`        | maker du virement   |
| `GET /api/transfers/{id}` (avec la piste d'audit)   | maker ou personnel  |
| `GET /api/approvals?status=PENDING`                 | checkers, conformité |
| `POST /api/approvals/{transferId}/approve`, `/reject` | checkers          |
| `GET /api/compliance/cases?status=IN_REVIEW`        | conformité          |
| `POST /api/compliance/cases/{transferId}/clear`, `/reject` | conformité   |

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

Lancer le test de charge (10 000 virements) :

```bash
docker compose run --rm load-tests
```

## Indicateurs

| Indicateur                              | Cible  |
| --------------------------------------- | ------ |
| Transitions interdites exécutées        | 0      |
| Virements approuvés par leur initiateur | 0      |
| Doubles débits ou écarts non expliqués  | 0      |
| Taux de traitement automatique          | ≥ 80 % |
| Délai médian sans validation humaine    | < 5 s  |

## Feuille de route

- [x] Socle : monolithe modulaire, module `ledger`
- [x] Workflow : modules `transfer`, `screening`, `approval`, API REST, scénarios 1 à 8 testés jusqu'à `APPROVED`
- [ ] Back-office React : virements, file d'approbation, revue conformité
- [ ] Exécution : module `settlement`, simulateur de rail, réconciliation
- [ ] Simulation : 10 scénarios, test de charge, collecte des indicateurs
- [ ] Restitution : rapport, tableau de bord, article de blog

## Licence

MIT
