package sn.kora.transfers.settlement.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import sn.kora.transfers.events.PaymentFailed;
import sn.kora.transfers.events.PaymentOrderSent;
import sn.kora.transfers.events.PaymentSettled;
import sn.kora.transfers.events.PaymentUnknown;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;

class PaymentOrderTests {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

  @Test
  void newOrderIsSentAndAnnounced() {
    var order = send();

    assertThat(order.status()).isEqualTo(OrderStatus.SENT);
    assertThat(order.pullEvents()).singleElement().isInstanceOf(PaymentOrderSent.class);
  }

  @Test
  void timeoutMakesTheOrderUnknownOnce() {
    var order = sent();

    order.recordSendOutcome(new RailOutcome.NoAnswer("RAIL_TIMEOUT"), NOW);
    order.reconcile(new RailOutcome.Pending(), NOW);

    assertThat(order.status()).isEqualTo(OrderStatus.UNKNOWN);
    assertThat(order.pullEvents()).singleElement().isInstanceOf(PaymentUnknown.class);
  }

  @Test
  void reconciliationOfAnOrderUnknownToTheRailFailsIt() {
    var order = sent();
    order.recordSendOutcome(new RailOutcome.NoAnswer("RAIL_TIMEOUT"), NOW);
    order.pullEvents();

    order.reconcile(new RailOutcome.NotFound(), NOW);

    assertThat(order.status()).isEqualTo(OrderStatus.FAILED);
    assertThat(order.failureReason()).isEqualTo(PaymentOrder.NOT_RECEIVED_BY_RAIL);
    assertThat(order.pullEvents()).singleElement().isInstanceOfSatisfying(PaymentFailed.class,
        failed -> assertThat(failed.byReconciliation()).isTrue());
  }

  @Test
  void finalOutcomeIsNeverRevisited() {
    var order = sent();
    order.recordSendOutcome(new RailOutcome.Settled(), NOW);
    assertThat(order.pullEvents()).singleElement().isInstanceOf(PaymentSettled.class);

    order.recordSendOutcome(new RailOutcome.Rejected("LATE"), NOW);
    order.reconcile(new RailOutcome.NotFound(), NOW);

    assertThat(order.status()).isEqualTo(OrderStatus.SETTLED);
    assertThat(order.pullEvents()).isEmpty();
  }

  @Test
  void sendOutcomeIsIgnoredOnceReconciliationHasResolvedTheOrder() {
    var order = sent();
    order.reconcile(new RailOutcome.Rejected("ACCOUNT_CLOSED"), NOW);
    order.pullEvents();

    order.recordSendOutcome(new RailOutcome.Settled(), NOW);

    assertThat(order.status()).isEqualTo(OrderStatus.FAILED);
    assertThat(order.pullEvents()).isEmpty();
  }

  private static PaymentOrder sent() {
    var order = send();
    order.pullEvents();
    return order;
  }

  private static PaymentOrder send() {
    return PaymentOrder.send(
        TransferId.newId(), AccountNumber.of("SN-KORA-000123"), "Moustapha Fall", "SN-BICI-004211",
        Money.xof(150_000), PaymentChannel.INTERBANK, NOW);
  }
}
