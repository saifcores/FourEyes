# Machine à états du virement

Un virement passe par **10 états**, dont **4 finaux** : `SETTLED`, `FAILED`, `REJECTED` et `CANCELLED`.
`UNKNOWN` est un état d'attente, levé uniquement par la réconciliation.

Par rapport à l'étude de cas initiale, l'état `CANCELLED` est ajouté ([ADR-0004](adr/0004-pas-de-modification-apres-soumission.md))
et les fonds sont réservés dès la fin des contrôles automatiques ([ADR-0002](adr/0002-reservation-des-fonds-apres-controles.md)).

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> SUBMITTED : soumission (maker)
    DRAFT --> CANCELLED : annulation (maker)

    SUBMITTED --> APPROVED : approbation automatique + fonds réservés
    SUBMITTED --> PENDING_APPROVAL : validation humaine ou revue conformité requise
    SUBMITTED --> REJECTED : contrôle bloquant ou réservation refusée

    PENDING_APPROVAL --> APPROVED : dernier niveau approuvé + fonds réservés
    PENDING_APPROVAL --> REJECTED : rejet checker, rejet conformité, expiration 48 h, réservation refusée
    PENDING_APPROVAL --> CANCELLED : annulation (maker)

    APPROVED --> PROCESSING : ordre de paiement envoyé au rail
    PROCESSING --> SETTLED : rail confirme
    PROCESSING --> FAILED : rail rejette
    PROCESSING --> UNKNOWN : timeout du rail (30 s)
    UNKNOWN --> SETTLED : réconciliation
    UNKNOWN --> FAILED : réconciliation

    SETTLED --> [*]
    FAILED --> [*]
    REJECTED --> [*]
    CANCELLED --> [*]
```

## Table des transitions autorisées

Toute transition absente de cette table est refusée : la commande échoue, l'état reste inchangé et la tentative est journalisée.
Le rejeu d'un événement déjà appliqué (même transition, état cible déjà atteint) est ignoré sans être compté comme tentative interdite.

| De | Vers | Déclencheur | Effet sur les fonds |
| --- | --- | --- | --- |
| — | `DRAFT` | `CreateTransfer` | aucun |
| `DRAFT` | `SUBMITTED` | `SubmitTransfer` | aucun |
| `DRAFT` | `CANCELLED` | `CancelTransfer` | aucun |
| `SUBMITTED` | `APPROVED` | `ApprovalDecided(AUTO)` et `FundsReserved` | hold actif |
| `SUBMITTED` | `PENDING_APPROVAL` | `ApprovalRequired` ou `ScreeningCompleted(REVIEW)` | hold actif, ou aucun pendant la revue conformité |
| `SUBMITTED` | `REJECTED` | `ScreeningCompleted(BLOCKED)` ou `FundsReservationFailed` | aucun hold ou hold libéré |
| `PENDING_APPROVAL` | `APPROVED` | `ApprovalDecided(APPROVED)` au dernier niveau et `FundsReserved` | hold actif |
| `PENDING_APPROVAL` | `REJECTED` | rejet checker ou conformité, expiration, `FundsReservationFailed` | hold libéré |
| `PENDING_APPROVAL` | `CANCELLED` | `CancelTransfer` | hold libéré |
| `APPROVED` | `PROCESSING` | `PaymentOrderSent` | hold capturé : client → transit |
| `PROCESSING` | `SETTLED` | `PaymentSettled` | transit → compensation |
| `PROCESSING` | `FAILED` | `PaymentFailed` | extourne : transit → client |
| `PROCESSING` | `UNKNOWN` | `PaymentUnknown` | fonds restent en transit |
| `UNKNOWN` | `SETTLED` | réconciliation | transit → compensation |
| `UNKNOWN` | `FAILED` | réconciliation | extourne : transit → client |

## Chaîne d'événements

```text
TransferSubmitted ──► screening ──► ScreeningCompleted
                                     ├─ BLOCKED ─────────────────────────────► transfer : REJECTED
                                     ├─ REVIEW  ──► revue conformité ─┬─ rejet ► BLOCKED (+ déclaration simulée)
                                     │                                └─ levée ► PASSED
                                     └─ PASSED ─┬─► ledger   : FundsReserved | FundsReservationFailed
                                                └─► approval : ApprovalDecided(AUTO) | ApprovalRequired(N1|N2)

transfer : fonds réservés ET approbation finale ──► TransferApproved
TransferApproved ──► settlement : PaymentOrder SENT ──► PaymentOrderSent ──► ledger : capture
rail ──► PaymentSettled | PaymentFailed | PaymentUnknown ──► ledger : règlement | extourne
TransferRejected | TransferCancelled ──► ledger : libération du hold ; approval : clôture de la demande
```

Le module `transfer` fait la jointure : il ne passe en `APPROVED` qu'après avoir reçu **à la fois**
la réservation des fonds et l'approbation finale, quel que soit l'ordre d'arrivée des deux événements.

Les événements du rail sont eux aussi acceptés dans n'importe quel ordre : si le résultat
(`PaymentSettled`, `PaymentFailed`, `PaymentUnknown`) arrive avant `PaymentOrderSent`, le passage par
`PROCESSING` est appliqué et journalisé dans la même réaction. Dans ce cas, plusieurs transitions partagent
le même horodatage ; la piste d'audit est donc triée par ordre d'insertion (`transition_log.seq`).
Une transition déclenchée par la réconciliation porte le motif `RECONCILIATION`.
