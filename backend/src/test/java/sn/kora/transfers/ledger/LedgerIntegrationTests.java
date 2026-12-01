package sn.kora.transfers.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.AssertablePublishedEvents;

import sn.kora.transfers.TestcontainersConfiguration;
import sn.kora.transfers.events.FundsReservationFailed;
import sn.kora.transfers.events.FundsReserved;
import sn.kora.transfers.events.ReservationRefusal;
import sn.kora.transfers.ledger.application.LedgerService;
import sn.kora.transfers.ledger.application.ReservationResult;
import sn.kora.transfers.ledger.domain.InternalAccounts;
import sn.kora.transfers.ledger.domain.LedgerRuleViolation;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;

@ApplicationModuleTest
@Import(TestcontainersConfiguration.class)
class LedgerIntegrationTests {

  private static final AtomicInteger NEXT_ACCOUNT = new AtomicInteger(500_001);

  @Autowired
  LedgerService ledger;

  @Autowired
  JdbcClient jdbc;

  @Test
  void reservesFundsAndPublishesTheEventInTheSameTransaction(AssertablePublishedEvents events) {
    var account = openAccount(1_000_000);
    var transferId = TransferId.newId();

    var result = ledger.reserve(transferId, account, Money.xof(150_000));

    assertThat(result).isInstanceOf(ReservationResult.Reserved.class);
    assertThat(available(account)).isEqualTo(Money.xof(850_000));
    assertThat(events).contains(FundsReserved.class)
        .matching(FundsReserved::transferId, transferId::equals);
  }

  @Test
  void refusesInsufficientFundsWithoutPlacingAHold(AssertablePublishedEvents events) {
    var account = openAccount(1_000_000);
    var transferId = TransferId.newId();

    var result = ledger.reserve(transferId, account, Money.xof(3_000_000));

    assertThat(result).isEqualTo(new ReservationResult.Refused(ReservationRefusal.INSUFFICIENT_FUNDS));
    assertThat(holdCount(transferId)).isZero();
    assertThat(events).contains(FundsReservationFailed.class)
        .matching(FundsReservationFailed::reason, ReservationRefusal.INSUFFICIENT_FUNDS::equals);
  }

  @Test
  void replayingAReservationDoesNotPlaceASecondHold() {
    var account = openAccount(1_000_000);
    var transferId = TransferId.newId();

    var first = ledger.reserve(transferId, account, Money.xof(400_000));
    var replay = ledger.reserve(transferId, account, Money.xof(400_000));

    assertThat(replay).isEqualTo(first);
    assertThat(holdCount(transferId)).isOne();
    assertThat(available(account)).isEqualTo(Money.xof(600_000));
  }

  @Test
  void settlementMovesFundsFromCustomerToClearingThroughTransit() {
    var account = openAccount(1_000_000);
    var transferId = TransferId.newId();
    var transitBefore = book(InternalAccounts.TRANSIT);
    var clearingBefore = book(InternalAccounts.clearingFor(PaymentChannel.INTERBANK));
    ledger.reserve(transferId, account, Money.xof(150_000));

    ledger.capture(transferId);
    ledger.settle(transferId, PaymentChannel.INTERBANK);
    ledger.settle(transferId, PaymentChannel.INTERBANK);

    var snapshot = ledger.findAccount(account).orElseThrow();
    assertThat(snapshot.bookBalance()).isEqualTo(Money.xof(850_000));
    assertThat(snapshot.heldAmount()).isEqualTo(Money.ZERO);
    assertThat(book(InternalAccounts.TRANSIT)).isEqualTo(transitBefore);
    assertThat(book(InternalAccounts.clearingFor(PaymentChannel.INTERBANK)))
        .isEqualTo(clearingBefore.plus(Money.xof(150_000)));
  }

  @Test
  void railRejectionReversesTheCapturedAmount() {
    var account = openAccount(5_000_000);
    var transferId = TransferId.newId();
    ledger.reserve(transferId, account, Money.xof(2_000_000));
    ledger.capture(transferId);

    ledger.reverse(transferId);
    ledger.reverse(transferId);

    assertThat(ledger.findAccount(account).orElseThrow().availableBalance()).isEqualTo(Money.xof(5_000_000));
    assertThat(journalTypes(transferId)).containsExactlyInAnyOrder("CAPTURE", "REVERSAL");
    assertThatThrownBy(() -> ledger.settle(transferId, PaymentChannel.INTERBANK))
        .isInstanceOf(LedgerRuleViolation.class);
  }

  @Test
  void releasingAHoldRestoresTheAvailableBalance() {
    var account = openAccount(1_000_000);
    var transferId = TransferId.newId();
    ledger.reserve(transferId, account, Money.xof(700_000));

    ledger.release(transferId);
    ledger.release(transferId);

    assertThat(available(account)).isEqualTo(Money.xof(1_000_000));
    assertThatThrownBy(() -> ledger.capture(transferId)).isInstanceOf(LedgerRuleViolation.class);
  }

  @Test
  void refusesReservationsOnABlockedAccount() {
    var account = openAccount(1_000_000);
    ledger.changeStatus(account, AccountStatus.BLOCKED);

    var result = ledger.reserve(TransferId.newId(), account, Money.xof(1_000));

    assertThat(result).isEqualTo(new ReservationResult.Refused(ReservationRefusal.ACCOUNT_BLOCKED));
  }

  @Test
  void concurrentReservationsNeverOverdrawTheAccount() throws Exception {
    var account = openAccount(1_000_000);
    var attempts = 50;
    var start = new CountDownLatch(1);
    var tasks = new ArrayList<Callable<ReservationResult>>();
    for (var i = 0; i < attempts; i++) {
      tasks.add(() -> {
        start.await();
        return ledger.reserve(TransferId.newId(), account, Money.xof(100_000));
      });
    }

    List<ReservationResult> results;
    try (var executor = Executors.newFixedThreadPool(16)) {
      var futures = tasks.stream().map(executor::submit).toList();
      start.countDown();
      results = new ArrayList<>();
      for (var future : futures) {
        results.add(future.get());
      }
    }

    assertThat(results).filteredOn(ReservationResult.Reserved.class::isInstance).hasSize(10);
    assertThat(results).filteredOn(ReservationResult.Refused.class::isInstance).hasSize(40);
    assertThat(available(account)).isEqualTo(Money.ZERO);
  }

  @Test
  void everyJournalIsBalanced() {
    var account = openAccount(3_000_000);
    var transferId = TransferId.newId();
    ledger.reserve(transferId, account, Money.xof(1_200_000));
    ledger.settle(transferId, PaymentChannel.MOBILE_MONEY);

    var unbalanced = jdbc.sql("""
        SELECT count(*) FROM (
          SELECT journal_id FROM ledger.ledger_entry
          GROUP BY journal_id HAVING sum(debit_xof) <> sum(credit_xof)
        ) unbalanced
        """).query(Long.class).single();

    assertThat(unbalanced).isZero();
  }

  private AccountNumber openAccount(long openingBalance) {
    var number = AccountNumber.of("SN-KORA-%06d".formatted(NEXT_ACCOUNT.getAndIncrement()));
    ledger.openCustomerAccount(number, Money.xof(openingBalance));
    return number;
  }

  private Money available(AccountNumber account) {
    return ledger.findAccount(account).orElseThrow().availableBalance();
  }

  private Money book(AccountNumber account) {
    return ledger.findAccount(account).orElseThrow().bookBalance();
  }

  private long holdCount(TransferId transferId) {
    return jdbc.sql("SELECT count(*) FROM ledger.hold WHERE transfer_id = :id")
        .param("id", transferId.value()).query(Long.class).single();
  }

  private List<String> journalTypes(TransferId transferId) {
    return jdbc.sql("SELECT type FROM ledger.journal WHERE transfer_id = :id")
        .param("id", transferId.value()).query(String.class).list();
  }
}
