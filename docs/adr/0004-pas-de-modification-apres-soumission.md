# ADR-0004 — Pas de modification après soumission

- Statut : accepté
- Date : 2026-12-01

## Contexte

La règle 6 de l'étude (« toute modification après soumission annule les approbations déjà obtenues ») n'a pas
de transition correspondante dans la machine à états, et le cas d'usage `CancelTransfer` n'a pas d'état cible.

## Décision

- Un virement n'est modifiable qu'en `DRAFT`. Une fois soumis, ses données (compte, bénéficiaire, montant,
  canal) sont immuables.
- Pour corriger un virement soumis, le maker l'annule (`CANCELLED`) puis en crée un nouveau.
- L'annulation est possible en `DRAFT` et en `PENDING_APPROVAL`. Elle est refusée en `SUBMITTED`
  (traitement automatique en cours, quelques secondes) et après `APPROVED`.
- `CANCELLED` est un état final ; le hold éventuel est libéré et la demande d'approbation close.

## Conséquences

- La règle 6 est satisfaite par construction : une approbation porte toujours sur des données immuables.
- La machine à états compte 10 états, dont 4 finaux.
- Les données d'un virement peuvent être lues par les autres modules sans risque de changement.
