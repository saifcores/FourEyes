package sn.kora.transfers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import sn.kora.transfers.screening.KycLevel;
import sn.kora.transfers.shared.PaymentChannel;

/** Scénarios 9 et 10 de l'étude de cas, et cas limites du règlement (ADR-0003, ADR-0006). */
class SettlementScenarioTests extends ScenarioSupport {

  @Test
  void scenario9_railTimeoutLeavesTheTransferUnknownUntilReconciliationSettlesIt() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK, "SN-SLOW-004211");
    var transferId = createTransfer(account, beneficiary, 150_000, PaymentChannel.INTERBANK, newKey()).field("id");

    awaitStatus(transferId, "UNKNOWN");
    awaitBalances(account, 49_850_000, 0);
    assertThat(journalTypes(transferId)).containsExactly("CAPTURE");

    awaitReconciledStatus(transferId, "SETTLED");

    awaitBalances(account, 49_850_000, 0);
    assertThat(journalTypes(transferId)).containsExactlyInAnyOrder("CAPTURE", "SETTLEMENT");
    assertThat(FakeRail.instance().submissionsOf(orderIdOf(transferId))).isEqualTo(1);
    var order = get("mamadou", "/api/settlement/orders/" + transferId);
    assertThat(order.field("resolvedByReconciliation")).isEqualTo("true");
    assertThat(history(transferId)).extracting(entry -> entry.get("to"))
        .containsSubsequence("PROCESSING", "UNKNOWN", "SETTLED");
  }

  @Test
  void scenario10_railRejectionCapturesThenReversesTheFunds() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK, "SN-CLOSED-004211");
    var transferId = createTransfer(account, beneficiary, 150_000, PaymentChannel.INTERBANK, newKey()).field("id");

    awaitStatus(transferId, "FAILED");

    awaitBalances(account, 50_000_000, 0);
    await().atMost(TIMEOUT).untilAsserted(() ->
        assertThat(journalTypes(transferId)).containsExactlyInAnyOrder("CAPTURE", "REVERSAL"));
    assertThat(history(transferId)).last()
        .satisfies(entry -> assertThat(entry.get("reason")).isEqualTo("ACCOUNT_CLOSED"));
  }

  @Test
  void scenario10_failedTransferGivesBackItsDailyLimit() {
    var account = openAccount(KycLevel.LEVEL_1, 1_500_000);
    var closed = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK, "SN-CLOSED-004211");
    var open = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK);

    var failed = createTransfer(account, closed, 450_000, PaymentChannel.INTERBANK, newKey()).field("id");
    awaitStatus(failed, "FAILED");
    awaitBalances(account, 1_500_000, 0);
    var first = createTransfer(account, open, 450_000, PaymentChannel.INTERBANK, newKey()).field("id");
    awaitStatus(first, "SETTLED");
    var second = createTransfer(account, open, 450_000, PaymentChannel.INTERBANK, newKey()).field("id");

    awaitStatus(second, "SETTLED");
    awaitBalances(account, 600_000, 0);
  }

  @Test
  void orderNeverReceivedByTheRailFailsAtReconciliationWithoutBeingResent() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK, "SN-LOST-004211");
    var transferId = createTransfer(account, beneficiary, 150_000, PaymentChannel.INTERBANK, newKey()).field("id");
    awaitStatus(transferId, "UNKNOWN");

    awaitReconciledStatus(transferId, "FAILED");

    awaitBalances(account, 50_000_000, 0);
    assertThat(FakeRail.instance().submissionsOf(orderIdOf(transferId))).isEqualTo(1);
    var order = get("mamadou", "/api/settlement/orders/" + transferId);
    assertThat(order.field("failureReason")).isEqualTo("NOT_RECEIVED_BY_RAIL");
  }

  @Test
  void transitBalanceMatchesOpenOrdersAfterReconciliation() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK, "SN-SLOW-004211");
    var transferId = createTransfer(account, beneficiary, 150_000, PaymentChannel.INTERBANK, newKey()).field("id");
    awaitStatus(transferId, "UNKNOWN");
    awaitBalances(account, 49_850_000, 0);

    var report = post("mamadou", "/api/settlement/reconciliation", Map.of());

    assertThat(report.status().value()).isEqualTo(200);
    assertThat(((Number) report.body().get("openOrdersTotalXof")).longValue()).isGreaterThanOrEqualTo(150_000);
    assertThat(((Number) report.body().get("differenceXof")).longValue()).isZero();
    awaitReconciledStatus(transferId, "SETTLED");
  }

  @Test
  void settlementEndpointsAreReservedToOperations() {
    assertThat(post("moussa", "/api/settlement/reconciliation", Map.of()).status().value()).isEqualTo(403);
    assertThat(get("aissatou", "/api/settlement/orders").status().value()).isEqualTo(403);
  }

  private void awaitReconciledStatus(String transferId, String expected) {
    await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(500)).untilAsserted(() -> {
      post("mamadou", "/api/settlement/reconciliation", Map.of());
      assertThat(transferStatus(transferId)).isEqualTo(expected);
    });
  }

  private UUID orderIdOf(String transferId) {
    return UUID.fromString(get("mamadou", "/api/settlement/orders/" + transferId).field("orderId"));
  }
}
