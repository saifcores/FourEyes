package sn.kora.transfers.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import sn.kora.transfers.ledger.ReservationRefusal;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;

class LedgerDomainTests {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

  @Nested
  class Journals {

    @Test
    void acceptsABalancedMove() {
      var entry = JournalEntry.move(
          JournalType.CAPTURE, TransferId.newId(), UUID.randomUUID(), UUID.randomUUID(), Money.xof(150_000), NOW);

      assertThat(entry.postings()).hasSize(2);
    }

    @Test
    void refusesAnUnbalancedJournal() {
      var postings = List.of(
          Posting.debit(UUID.randomUUID(), Money.xof(100)),
          Posting.credit(UUID.randomUUID(), Money.xof(90)));

      assertThatThrownBy(() -> JournalEntry.post(JournalType.CAPTURE, TransferId.newId(), postings, NOW))
          .isInstanceOf(LedgerRuleViolation.class)
          .hasMessageContaining("déséquilibré");
    }

    @Test
    void refusesALineThatIsBothDebitAndCredit() {
      assertThatThrownBy(() -> new Posting(UUID.randomUUID(), Money.xof(10), Money.xof(10)))
          .isInstanceOf(LedgerRuleViolation.class);
    }

    @Test
    void requiresATransferExceptForOpeningJournals() {
      assertThatThrownBy(() -> JournalEntry.move(
          JournalType.CAPTURE, null, UUID.randomUUID(), UUID.randomUUID(), Money.xof(10), NOW))
          .isInstanceOf(LedgerRuleViolation.class);
    }
  }

  @Nested
  class Holds {

    @Test
    void isCapturedOrReleasedOnlyOnce() {
      var hold = Hold.place(TransferId.newId(), UUID.randomUUID(), Money.xof(2_000_000), NOW);

      hold.capture(NOW);

      assertThat(hold.status()).isEqualTo(HoldStatus.CAPTURED);
      assertThatThrownBy(() -> hold.release(NOW)).isInstanceOf(LedgerRuleViolation.class);
      assertThatThrownBy(() -> hold.capture(NOW)).isInstanceOf(LedgerRuleViolation.class);
    }
  }

  @Nested
  class Accounts {

    private final Account account = Account.openCustomer(AccountNumber.of("SN-KORA-000123"), NOW);

    @Test
    void refusesAReservationAboveTheAvailableBalance() {
      assertThat(account.refusalFor(Money.xof(3_000_000), Money.xof(1_000_000)))
          .contains(ReservationRefusal.INSUFFICIENT_FUNDS);
    }

    @Test
    void acceptsAReservationOfExactlyTheAvailableBalance() {
      assertThat(account.refusalFor(Money.xof(1_000_000), Money.xof(1_000_000))).isEmpty();
    }

    @Test
    void refusesAnyReservationOnABlockedAccount() {
      account.block();

      assertThat(account.refusalFor(Money.xof(1), Money.xof(1_000_000)))
          .contains(ReservationRefusal.ACCOUNT_BLOCKED);
    }
  }
}
