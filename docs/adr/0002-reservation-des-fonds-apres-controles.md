# ADR-0002 — Réserver les fonds dès la fin des contrôles automatiques

- Statut : accepté
- Date : 2026-12-01

## Contexte

L'étude de cas prévoit un contrôle de provision à la soumission, mais ne pose le hold qu'après l'approbation.
Une approbation pouvant durer jusqu'à 48 h, le solde peut être consommé entre-temps, et deux soumissions
simultanées peuvent passer le contrôle de provision toutes les deux. La machine à états initiale ne prévoit
aucune issue si la réservation échoue après approbation.

## Décision

- Le module `ledger` écoute `ScreeningCompleted(PASSED)` et pose le hold immédiatement.
  Il publie `FundsReserved` ou `FundsReservationFailed`.
- `screening` garde un contrôle de provision en lecture (rejet rapide, scénario 5 : aucun hold).
  La réservation reste la seule garantie : elle se fait sous verrou du compte (`SELECT … FOR UPDATE`).
- `approval` écoute le même événement en parallèle et publie `ApprovalDecided(AUTO)` ou `ApprovalRequired`.
- `transfer` ne passe en `APPROVED` qu'après avoir reçu la réservation **et** l'approbation finale.
- Tout rejet, annulation ou expiration (`TransferRejected`, `TransferCancelled`) libère le hold.
- Pendant une revue conformité, aucun hold n'est posé : il l'est à la levée de l'alerte
  (`ScreeningCompleted(PASSED)` émis par la revue).

## Garanties en base (schéma `ledger`)

- Un seul hold par virement : `UNIQUE (transfer_id)`.
- Solde disponible d'un compte client = Σ crédits − Σ débits − Σ holds actifs, **jamais négatif** :
  un trigger de contrainte différé le vérifie à chaque commit qui touche un hold ou une écriture.

## Conséquences

- Les fonds d'un virement en attente d'approbation sont immobilisés : c'est le comportement attendu
  d'une banque, et cela supprime la course entre contrôle et réservation.
- Le rejet pour provision peut survenir après la soumission (`FundsReservationFailed`) même si le
  contrôle en lecture était passé ; le motif reste « provision insuffisante ».
