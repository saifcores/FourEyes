# ADR-0003 — Modèle comptable : hold, compte de transit, extourne

- Statut : accepté
- Date : 2026-12-01

## Contexte

L'étude annonce pour le scénario 10 « hold libéré + extourne ». Les deux ne peuvent pas être vrais en même
temps : tant que le hold est actif, aucun débit n'a été passé et il n'y a rien à extourner.

## Décision

Le ledger est en partie double, en ajout seul. Les soldes sont calculés à partir des écritures, jamais stockés.

| Étape | Hold | Écriture (débit → crédit) | Journal |
| --- | --- | --- | --- |
| Ouverture d'un compte client | — | fonds propres → client | `OPENING` |
| Contrôles passés | `ACTIVE` | aucune | — |
| Ordre envoyé au rail (`PROCESSING`) | `CAPTURED` | client → transit | `CAPTURE` |
| Règlement confirmé (`SETTLED`) | `CAPTURED` | transit → compensation du canal | `SETTLEMENT` |
| Rejet du rail (`FAILED`) | `CAPTURED` | transit → client | `REVERSAL` |
| Rejet ou annulation avant envoi | `RELEASED` | aucune | — |

Comptes internes (numéros fictifs) :

| Compte | Numéro | Rôle |
| --- | --- | --- |
| Fonds propres | `SN-KORA-900000` | contrepartie des soldes d'ouverture |
| Transit virements sortants | `SN-KORA-900001` | fonds débités, en attente de règlement |
| Compensation interne | `SN-KORA-900010` | canal `INTERNAL` |
| Compensation interbancaire | `SN-KORA-900011` | canal `INTERBANK` |
| Compensation mobile money | `SN-KORA-900012` | canal `MOBILE_MONEY` |

Le scénario 10 devient : « FAILED, hold capturé puis extourné, solde client restauré ».
L'extourne capture d'abord le hold s'il ne l'est pas encore, car le rejet du rail peut être traité avant
l'événement d'envoi. Un virement rejeté par le rail a donc toujours une écriture `CAPTURE` et une `REVERSAL`.
Le plafond journalier consommé est aussi restitué.

## Garanties en base

- Chaque journal est équilibré (Σ débits = Σ crédits) : trigger de contrainte différé.
- Une ligne est soit au débit, soit au crédit, d'un montant strictement positif.
- `UNIQUE (transfer_id, type)` sur le journal : une capture, un règlement, une extourne au plus par virement.
- `journal` et `ledger_entry` refusent toute mise à jour ou suppression (trigger).

## Conséquences

- Un virement en `UNKNOWN` garde ses fonds sur le compte de transit : le solde de transit en fin de journée
  doit être égal à la somme des virements `PROCESSING` + `UNKNOWN`. C'est un contrôle de réconciliation.
- Le règlement est idempotent : rejouer `PaymentSettled` ne crée pas de seconde écriture.
