# ADR-0007 — Plafond journalier consommé de façon atomique

- Statut : accepté
- Date : 2026-12-01

## Contexte

Le scénario 6 impose un plafond journalier par niveau KYC (1 000 000 XOF au niveau 1, 20 000 000 XOF au niveau 2).
Calculer le cumul par une simple lecture laisse passer deux soumissions simultanées qui, ensemble, dépassent le plafond.

## Décision

- `screening` tient une table `daily_usage (account_number, business_date, consumed_xof)`.
- La consommation se fait en une seule instruction atomique :

  ```sql
  INSERT INTO screening.daily_usage AS u (account_number, business_date, consumed_xof)
  VALUES (:account, :date, :amount)
  ON CONFLICT (account_number, business_date)
  DO UPDATE SET consumed_xof = u.consumed_xof + EXCLUDED.consumed_xof
  WHERE u.consumed_xof + EXCLUDED.consumed_xof <= :limit
  RETURNING consumed_xof;
  ```

  Aucune ligne retournée signifie « plafond dépassé » (si le montant seul dépasse le plafond, le contrôle
  est fait avant l'insertion).
- Le montant consommé est restitué si le virement finit `REJECTED`, `CANCELLED` ou `FAILED`.
- La journée de référence est la date civile à Dakar (`Africa/Dakar`, UTC+0).

## Conséquences

- Le contrôle de plafond est correct sous concurrence sans verrou applicatif.
- Le plafond compte les montants engagés (en cours et réglés), pas seulement les virements réglés.
