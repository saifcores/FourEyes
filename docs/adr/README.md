# Décisions d'architecture

| ADR                                                       | Décision                                                                   |
| --------------------------------------------------------- | -------------------------------------------------------------------------- |
| [0001](0001-monolithe-modulaire-spring-modulith.md)       | Monolithe modulaire Spring Modulith, outbox par le registre de publication |
| [0002](0002-reservation-des-fonds-apres-controles.md)     | Hold posé dès la fin des contrôles automatiques, pas après l'approbation   |
| [0003](0003-modele-comptable-transit.md)                  | Capture vers un compte de transit, règlement ou extourne depuis ce compte  |
| [0004](0004-pas-de-modification-apres-soumission.md)      | Aucune modification après soumission ; état `CANCELLED`                    |
| [0005](0005-matrice-approbation-separation-des-taches.md) | Matrice d'approbation et quatre yeux garantis en base                      |
| [0006](0006-exactement-une-fois-vers-le-rail.md)          | Écouteurs idempotents, aucun renvoi automatique au rail                    |
| [0007](0007-plafond-journalier-sous-verrou.md)            | Plafond journalier consommé par une instruction SQL atomique               |
