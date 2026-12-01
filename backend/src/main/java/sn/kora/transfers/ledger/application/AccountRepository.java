package sn.kora.transfers.ledger.application;

import java.util.Optional;
import java.util.UUID;

import sn.kora.transfers.ledger.domain.Account;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;

public interface AccountRepository {

  Optional<Account> findByNumber(AccountNumber number);

  /** Charge le compte et le verrouille jusqu'à la fin de la transaction. */
  Optional<Account> lockByNumber(AccountNumber number);

  void insert(Account account);

  void update(Account account);

  /** Solde comptable : Σ crédits − Σ débits. */
  Money bookBalance(UUID accountId);
}
