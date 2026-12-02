# ADR-0006 — Idempotence des écouteurs et envoi unique au rail

- Statut : accepté
- Date : 2026-12-01

## Contexte

Le registre de publication de Spring Modulith rejoue tout événement dont l'écouteur n'a pas abouti.
Si l'application s'arrête pendant l'appel au rail, `TransferApproved` serait rejoué et l'ordre renvoyé,
ce qui contredit le scénario 9 (« aucun renvoi automatique ») et peut créer un double débit côté rail.

## Décision

**Écouteurs idempotents.** Chaque écouteur s'appuie sur une clé naturelle unique en base :

| Module | Clé d'idempotence |
| --- | --- |
| `transfer` | état cible déjà atteint : rejeu ignoré |
| `ledger` | `hold.transfer_id`, `journal (transfer_id, type)` |
| `approval` | `approval_request.transfer_id` |
| `settlement` | `payment_order.transfer_id` |

**Envoi au rail.**

1. `settlement` crée le `PaymentOrder` et le passe à `SENT` dans une transaction **validée avant** l'appel HTTP.
2. À la réception d'un événement pour un ordre déjà `SENT` ou au-delà, aucun envoi n'est fait.
3. Un timeout (30 s) ou une erreur réseau après envoi donne `UNKNOWN`, jamais un renvoi.
4. Le simulateur de rail déduplique les ordres par identifiant et expose leur statut.
5. La réconciliation interroge le rail pour chaque ordre `UNKNOWN` et publie `PaymentSettled` ou `PaymentFailed`.
   Elle tourne en fin de journée, et périodiquement pendant la simulation.

**Appels longs.** Les écouteurs sont asynchrones et tournent sur des threads virtuels, afin qu'un rail lent
ne bloque pas le reste du workflow. L'écouteur d'envoi n'utilise pas `@ApplicationModuleListener`, qui
ouvrirait une transaction pendant tout l'appel au rail. Il utilise `@Async` avec `@TransactionalEventListener`
et deux transactions courtes : l'une enregistre l'ordre `SENT`, l'autre enregistre la réponse.

**Réconciliation.**

- Elle n'interroge que les ordres `SENT` ou `UNKNOWN` envoyés depuis plus de
  `kora.settlement.reconciliation-grace-period` (60 s, soit le double du timeout). Une requête encore en vol
  ne doit pas être prise pour un ordre jamais reçu.
- Selon la réponse du rail :

  | Réponse du rail | Résultat |
  | --- | --- |
  | réglé | `PaymentSettled` |
  | rejeté | `PaymentFailed` avec le motif du rail |
  | ordre inconnu (404) | `PaymentFailed(NOT_RECEIVED_BY_RAIL)` : les fonds sont extournés |
  | en cours, ou pas de réponse | l'ordre reste `UNKNOWN` jusqu'à la passe suivante |

- Le module `transfer` accepte les événements du rail dans n'importe quel ordre. Si `PaymentSettled` arrive
  avant `PaymentOrderSent`, les transitions `APPROVED → PROCESSING → SETTLED` sont appliquées et
  journalisées ensemble.
- Le contrôle de fin de passe compare le solde du compte de transit au total des ordres ouverts
  (`POST /api/settlement/reconciliation`).

**Contrat du rail.**

- `POST /payments` est idempotent par `orderId`. La réponse est `SETTLED`, `REJECTED` ou `PENDING`.
- `GET /payments/{orderId}` renvoie le statut de l'ordre, ou 404 si le rail ne l'a jamais reçu.
- Une réponse 4xx est un rejet définitif. Une réponse 5xx, un timeout ou une erreur réseau donnent `UNKNOWN`.

## Conséquences

- Un ordre `SENT` dont l'application n'a jamais reçu la réponse est traité comme `UNKNOWN` par la réconciliation.
- L'indicateur « transitions interdites exécutées » ne compte pas les rejeux ignorés.
