package sn.kora.transfers.ledger;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.transaction.support.TransactionTemplate;

import sn.kora.transfers.TestcontainersConfiguration;
import sn.kora.transfers.ledger.application.LedgerService;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;

/** Les invariants du ledger tiennent en base, même si le code applicatif est contourné. */
@ApplicationModuleTest
@Import(TestcontainersConfiguration.class)
class LedgerDatabaseGuardsTests {

  @Autowired
  LedgerService ledger;

  @Autowired
  JdbcClient jdbc;

  @Autowired
  TransactionTemplate transaction;

  @Test
  void ledgerEntriesCannotBeUpdatedOrDeleted() {
    var account = AccountNumber.of("SN-KORA-800001");
    ledger.openCustomerAccount(account, Money.xof(500_000));

    assertThatThrownBy(() -> jdbc.sql("UPDATE ledger.ledger_entry SET credit_xof = credit_xof + 1").update())
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("ajout seul");
    assertThatThrownBy(() -> jdbc.sql("DELETE FROM ledger.journal").update())
        .isInstanceOf(DataAccessException.class)
        .hasMessageContaining("ajout seul");
  }

  @Test
  void anUnbalancedJournalIsRejectedAtCommit() {
    var account = AccountNumber.of("SN-KORA-800002");
    ledger.openCustomerAccount(account, Money.ZERO);
    var accountId = accountId(account);

    assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
      var journalId = UUID.randomUUID();
      jdbc.sql("INSERT INTO ledger.journal (id, type, transfer_id, posted_at) VALUES (:id, 'CAPTURE', :t, now())")
          .param("id", journalId).param("t", UUID.randomUUID()).update();
      jdbc.sql("""
          INSERT INTO ledger.ledger_entry (id, journal_id, account_id, debit_xof, credit_xof, at)
          VALUES (gen_random_uuid(), :journal, :account, 0, 1000, now())
          """).param("journal", journalId).param("account", accountId).update();
    })).hasMessageContaining("déséquilibré");
  }

  @Test
  void aHoldAboveTheAvailableBalanceIsRejectedAtCommit() {
    var account = AccountNumber.of("SN-KORA-800003");
    ledger.openCustomerAccount(account, Money.xof(1_000_000));
    var accountId = accountId(account);

    assertThatThrownBy(() -> jdbc.sql("""
        INSERT INTO ledger.hold (id, transfer_id, account_id, amount_xof, status, created_at, updated_at)
        VALUES (gen_random_uuid(), :transfer, :account, 1000001, 'ACTIVE', now(), now())
        """).param("transfer", TransferId.newId().value()).param("account", accountId).update())
        .hasMessageContaining("Solde disponible négatif");
  }

  @Test
  void aReleasedHoldCannotBeReactivated() {
    var account = AccountNumber.of("SN-KORA-800004");
    ledger.openCustomerAccount(account, Money.xof(1_000_000));
    var transferId = TransferId.newId();
    ledger.reserve(transferId, account, Money.xof(10_000));
    ledger.release(transferId);

    assertThatThrownBy(() -> jdbc.sql("UPDATE ledger.hold SET status = 'ACTIVE' WHERE transfer_id = :t")
        .param("t", transferId.value()).update())
        .hasMessageContaining("Modification de hold interdite");
  }

  private UUID accountId(AccountNumber account) {
    return jdbc.sql("SELECT id FROM ledger.account WHERE number = :n")
        .param("n", account.value()).query(UUID.class).single();
  }
}
