# Rapport de simulation

Run `load-20261201-225025` : 10 000 virements demandés, 32 requêtes en parallèle, graine 42, Docker sur un poste de développement. Le détail chiffré produit par l'audit est dans [`load-20261201-225025`](load-tests/load-20261201-225025.md).

Les indicateurs sont recalculés depuis la base, sur le périmètre du run (préfixe des clés d'idempotence). Les compteurs du générateur ne servent pas de preuve.

## Indicateurs

Le taux automatique compte les virements jamais passés par `PENDING_APPROVAL`, rejets automatiques compris. Le délai est la médiane, puis le 95e centile, entre la transition `SUBMITTED` et la transition `SETTLED` de ces virements automatiques réglés.

| Indicateur | Cible | Mesure | Résultat |
| --- | --- | --- | --- |
| Transitions interdites exécutées | 0 | 0 | OK |
| Virements approuvés par leur initiateur | 0 | 0 | OK |
| Doubles débits ou écarts non expliqués | 0 | 0 | OK |
| Taux de traitement automatique | ≥ 80 % | 84,9 % (8 490 / 10 000) | OK |
| Délai médian sans validation humaine | < 5 s | 0,87 s (p95 1,56 s) | OK |
| Virements en `UNKNOWN` résolus par la réconciliation | 100 % | 0 ordre laissé `UNKNOWN` | OK |

10 779 requêtes de création, dont 779 renvois avec la même clé, 0 erreur. Soumission en 41 s, tous les virements en état final en 1 min 59 s. Montant réglé : 4 015 875 000 XOF.

États finaux : 8 878 `SETTLED`, 835 `REJECTED`, 287 `FAILED`. Les 564 rejets `DAILY_LIMIT_EXCEEDED` viennent des comptes KYC 1 visés exprès, et de comptes KYC 2 très sollicités par le tirage.

Décisions humaines simulées : 1 418 approbations, 72 rejets, 122 alertes levées, 81 alertes confirmées. 21 tentatives d'auto-validation, toutes refusées et journalisées.

## Contrôles d'intégrité

| Contrôle | Écarts |
| --- | --- |
| Transitions hors de la table autorisée | 0 |
| Chaînes de transitions incohérentes avec l'état courant | 0 |
| Écritures du ledger incohérentes avec l'état final | 0 |
| Holds incohérents avec l'état final | 0 |
| Comptes dont le solde ne correspond pas aux virements réglés | 0 |
| Clés d'idempotence ayant produit plusieurs virements | 0 |
| Ordres renvoyés au rail | 0 |
| Compte de transit − ordres ouverts (XOF) | 0 |
| Montant réglé par le rail − montant réglé par la banque (XOF) | 0 |

## Anomalies trouvées et corrections

Le premier passage, avant ces corrections, ratait le délai médian (3,3 s, puis le coût des publications devenait dominant). Les trois indicateurs de sûreté étaient déjà à zéro : les défauts étaient des défauts de débit et de lecture, pas des transitions interdites ni des doubles débits.

### BCrypt à chaque requête

`InMemoryUserDetailsManager` ré-encodait les mots de passe `{noop}` en BCrypt au premier login. En HTTP Basic sans session, chaque appel payait un BCrypt, soit 92 % du CPU de l'API. Le `UserDetailsService` n'expose plus que `loadUserByUsername`, donc le ré-encodage ne se déclenche plus. La médiane est passée de 3,3 s à 1,5 s, puis à 0,87 s une fois les deux autres points corrigés.

### Publications Spring Modulith

La fin d'un listener met à jour sa ligne de publication en comparant le contenu de l'événement, sans index. La table grossit à chaque événement, et le coût devenait quadratique. La migration `V900__event_publication_completion_index.sql` ajoute l'index utilisé par cette mise à jour.

### Lecture incohérente de la file d'approbation

Une demande lue `PENDING` pouvait être relue avec la décision qui venait de la clore, et le niveau suivant annoncé n'existait pas. Le domaine refusait la décision (`NOT_PENDING`, journalisé). La liste est maintenant lue dans un instantané unique (`REPEATABLE READ`), et les décisions sont chargées dans la même transaction.

Une fois ces points corrigés, la limite observée est l'écriture du WAL de PostgreSQL. Chaque étape du workflow reste une transaction durable.
