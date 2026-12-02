# Quatre yeux, dix mille virements

Une banque qui envoie de l'argent ne peut pas se contenter d'un statut « en cours ». Chaque franc doit être réservé, validé par quelqu'un d'autre que celui qui l'a saisi, puis réglé une seule fois. Cette étude simule ce workflow, de la saisie jusqu'au rail de paiement, et mesure si les règles tiennent quand le volume monte.

## Personne ne valide son propre virement

Le virement passe par une machine à états. Un brouillon est soumis, les contrôles automatiques le laissent passer, le bloquent ou l'envoient en revue, puis une matrice décide s'il part seul ou s'il attend un checker, parfois deux. Les états finaux sont le règlement, l'échec, le rejet et l'annulation. Toute autre transition est refusée et journalisée.

La séparation des tâches est une contrainte de la base, pas une vérification oubliable dans un service : le validateur n'est jamais l'initiateur, et une même personne ne décide pas deux fois. Une tentative d'auto-validation ne modifie pas la demande. Elle laisse une trace.

Les fonds suivent le même rythme. Un hold est posé quand les contrôles sont passés. À l'envoi, le montant est capturé sur un compte de transit. Le règlement ou l'extourne vide ce compte. Le solde du transit doit coller au total des ordres encore ouverts.

## Un monolithe qui ne se mélange pas

Le code est un seul processus Spring Boot, découpé en modules : virement, contrôles, approbation, ledger, règlement. Un module n'appelle un autre que par une API publique ou par un événement. Une transaction ne modifie qu'un agrégat. Chaque module a son schéma, et le tableau de bord ne joint pas ces schémas : il lit des compteurs déjà calculés de chaque côté.

L'envoi au rail n'est jamais rejoué. Un timeout laisse l'ordre dans un état inconnu, et la réconciliation demande le statut au rail au lieu de renvoyer l'argent.

## Ce que dix mille virements ont montré

Un générateur a créé dix mille virements, avec des renvois de la même clé d'idempotence, des validateurs simulés et des makers qui tentaient de signer leurs propres opérations. L'audit a ensuite relu la base, sans faire confiance aux compteurs du générateur.

Les trois indicateurs de sûreté sont restés à zéro : aucune transition interdite, aucune auto-approbation, aucun écart de débit ou de réconciliation. Le traitement automatique a atteint 84,9 %, au-dessus des 80 % visés. Le délai médian entre la soumission et le règlement, pour les virements qui n'attendent personne, est de 0,87 seconde.

Le run a aussi montré trois défauts qui n'étaient pas des fautes métier. Le gestionnaire d'utilisateurs ré-encodait le mot de passe à chaque appel HTTP Basic, et ce hachage occupait presque tout le processeur. La table des publications d'événements était mise à jour sans index, et son coût devenait quadratique. Une lecture de la file d'approbation pouvait mélanger une demande encore ouverte avec la décision qui venait de la clore. Les trois sont corrigés. Ensuite, la limite observée est l'écriture durable de PostgreSQL, et c'est le choix : chaque étape du workflow reste une transaction.

Le détail chiffré est dans le [rapport de simulation](../rapport-simulation.md).
