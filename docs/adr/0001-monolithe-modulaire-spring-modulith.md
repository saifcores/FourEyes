# ADR-0001 — Monolithe modulaire avec Spring Modulith

- Statut : accepté
- Date : 2026-12-01

## Contexte

Le workflow couvre cinq contextes métier (`transfer`, `screening`, `approval`, `ledger`, `settlement`) qui doivent
rester découplés, sans le coût opérationnel de microservices pour une simulation de deux semaines.

## Décision

- Un seul déployable Spring Boot **4.2.0** sur Java **25**, avec Spring Modulith **2.2.0**.
- Chaque contexte est un package de premier niveau sous `sn.kora.transfers`. Seuls les types du package racine
  du module (API publique, événements, exceptions) sont visibles des autres modules ; les sous-packages
  `domain`, `application`, `infrastructure` et `web` sont internes.
- `shared` est un noyau partagé (`Money`, identifiants, `DomainEvent`), sans dépendance à Spring.
- Les modules communiquent par événements de domaine. Le registre de publication JPA de Spring Modulith
  (table `event_publication`) sert d'outbox : l'événement est enregistré dans la transaction métier et
  rejoué tant que l'écouteur n'a pas abouti.
- Chaque module possède son schéma PostgreSQL ; aucune jointure entre schémas.
- Règles vérifiées par les tests :
  - `ApplicationModules.of(...).verify()` ;
  - ArchUnit : les packages `domain` ne dépendent ni de Spring, ni de JPA, ni d'Hibernate.

## Conséquences

- La livraison des événements est « au moins une fois » : **chaque écouteur doit être idempotent**
  (voir [ADR-0006](0006-exactement-une-fois-vers-le-rail.md)).
- Les entités JPA vivent dans `infrastructure` et sont converties vers le modèle de domaine, ce qui ajoute
  un peu de code de correspondance.
- Seule exception synchrone entre modules : `screening` lit le solde disponible via `LedgerApi`.
