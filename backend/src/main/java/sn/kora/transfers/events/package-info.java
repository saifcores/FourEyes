/**
 * Contrat d'intégration entre modules : les événements de domaine publiés par chaque contexte.
 * Les regrouper ici évite les dépendances circulaires (transfer ↔ screening, ledger ↔ screening).
 */
package sn.kora.transfers.events;
