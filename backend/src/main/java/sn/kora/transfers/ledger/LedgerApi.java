package sn.kora.transfers.ledger;

import java.util.Optional;

import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;

/**
 * API publique du ledger. Les écritures (réservation, capture, règlement, extourne) ne sont pas exposées :
 * elles sont déclenchées par les événements des autres modules.
 */
public interface LedgerApi {

  /** Lecture synchrone autorisée pour le contrôle de provision de {@code screening}. */
  Optional<AccountSnapshot> findAccount(AccountNumber number);

  /** Ouvre un compte client crédité de son solde d'ouverture (données de simulation). */
  AccountSnapshot openCustomerAccount(AccountNumber number, Money openingBalance);

  /** Fonds débités des clients et pas encore réglés ni extournés : contrôle de réconciliation. */
  Money transitBalance();
}
