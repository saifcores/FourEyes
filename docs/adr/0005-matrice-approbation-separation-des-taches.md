# ADR-0005 — Matrice d'approbation et séparation des tâches

- Statut : accepté
- Date : 2026-12-01

## Contexte

L'étude laisse ouverts plusieurs cas : le cumul de critères, la suite d'une revue conformité levée, l'état cible
à l'expiration, et la contrainte `UNIQUE (transfer_id, approver_id)` qui deviendrait gênante si un virement
pouvait repasser en approbation.

## Décision

**Matrice.** Le niveau requis est le plus exigeant des critères applicables :

| Critère | Niveau |
| --- | --- |
| montant < S1, bénéficiaire connu, aucun signal | `AUTO` |
| S1 ≤ montant < S2, ou bénéficiaire créé depuis moins de 24 h | `N1` |
| montant ≥ S2 | `N1` puis `N2` |

S1, S2, la carence et l'expiration sont des paramètres de `application.yml`.

**Revue conformité.** Une alerte sanctions ou fraude envoie le virement en revue avant toute approbation.
Si l'analyste rejette, le virement est `REJECTED` et un événement de déclaration simulée est publié.
S'il lève l'alerte, la matrice s'applique sur le montant et le bénéficiaire ; le signal levé n'est plus compté.

**Séparation des tâches**, garantie en base dans le schéma `approval` :

- `approval_request` : une demande par virement (`UNIQUE (transfer_id)`), qui porte `maker_id` copié depuis le virement ;
- `approval` : une décision par validateur et par demande, `UNIQUE (approval_request_id, approver_id)` ;
- `CHECK (approver_id <> maker_id)` sur `approval`, où `maker_id` est recopié : la règle des quatre yeux
  devient une contrainte SQL et pas seulement un contrôle applicatif ;
- l'unicité par demande impose que N1 et N2 soient deux personnes différentes ;
- l'identité du validateur vient de l'utilisateur authentifié, jamais du corps de la requête.

**Expiration.** Une demande sans décision finale après 48 h passe le virement en `REJECTED`
(motif `APPROVAL_EXPIRED`) et libère le hold.

## Conséquences

- Avec l'[ADR-0004](0004-pas-de-modification-apres-soumission.md), une demande n'est jamais rouverte :
  la contrainte d'unicité par demande suffit.
- Une tentative d'auto-approbation est refusée par le service, journalisée, et le serait aussi par la base.
