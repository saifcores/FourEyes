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

**Appels longs.** Les écouteurs sont asynchrones (`@ApplicationModuleListener`), sur un pool de threads
dimensionné pour le test de charge, afin qu'un rail lent ne bloque pas le reste du workflow.

## Conséquences

- Un ordre `SENT` dont l'application n'a jamais reçu la réponse est traité comme `UNKNOWN` par la réconciliation.
- L'indicateur « transitions interdites exécutées » ne compte pas les rejeux ignorés.
