package sn.kora.transfers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;

import sn.kora.transfers.screening.KycLevel;
import sn.kora.transfers.shared.PaymentChannel;

/** Scénarios 1 à 8 de l'étude de cas, de bout en bout par l'API HTTP. */
class WorkflowScenarioTests extends ScenarioSupport {

  @Test
  void scenario1_routineTransferIsApprovedAutomaticallyAndSettled() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK);

    var created = createTransfer(account, beneficiary, 150_000, PaymentChannel.INTERBANK, newKey());

    assertThat(created.status().value()).isEqualTo(201);
    var transferId = created.field("id");
    awaitStatus(transferId, "SETTLED");
    awaitBalances(account, 49_850_000, 0);
    assertThat(journalTypes(transferId)).containsExactlyInAnyOrder("CAPTURE", "SETTLEMENT");
    assertThat(history(transferId)).extracting(entry -> entry.get("to"))
        .containsExactly("DRAFT", "SUBMITTED", "APPROVED", "PROCESSING", "SETTLED");
    var approval = approvalsIn("APPROVED").stream().filter(a -> transferId.equals(a.get("transferId"))).findFirst();
    assertThat(approval).hasValueSatisfying(a -> assertThat(a.get("requiredLevel")).isEqualTo("AUTO"));
  }

  @Test
  void scenario2_levelOneApprovalByAChecker() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Awa Ndiaye", PaymentChannel.MOBILE_MONEY);
    var transferId = createTransfer(account, beneficiary, 2_000_000, PaymentChannel.MOBILE_MONEY, newKey())
        .field("id");
    awaitStatus(transferId, "PENDING_APPROVAL");
    awaitBalances(account, 50_000_000, 2_000_000);

    var decision = post("moussa", "/api/approvals/%s/approve".formatted(transferId), Map.of("comment", "OK"));

    assertThat(decision.status().value()).isEqualTo(200);
    awaitStatus(transferId, "SETTLED");
    awaitBalances(account, 48_000_000, 0);
  }

  @Test
  void scenario3_levelTwoCheckerCannotDecideTwice() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Société Baobab SA", PaymentChannel.INTERBANK);
    var transferId = createTransfer(account, beneficiary, 12_000_000, PaymentChannel.INTERBANK, newKey())
        .field("id");
    awaitStatus(transferId, "PENDING_APPROVAL");

    var firstDecision = post("fatou", "/api/approvals/%s/approve".formatted(transferId), Map.of());
    assertThat(firstDecision.status().value()).isEqualTo(200);
    assertThat(firstDecision.field("nextLevel")).isEqualTo("N2");
    assertThat(transferStatus(transferId)).isEqualTo("PENDING_APPROVAL");

    var sameCheckerAgain = post("fatou", "/api/approvals/%s/approve".formatted(transferId), Map.of());
    assertThat(sameCheckerAgain.status().value()).isEqualTo(409);

    var levelOneCannotFinish = post("moussa", "/api/approvals/%s/approve".formatted(transferId), Map.of());
    assertThat(levelOneCannotFinish.status().value()).isEqualTo(403);
    assertThat(transferStatus(transferId)).isEqualTo("PENDING_APPROVAL");
  }

  @Test
  void scenario3_levelOneThenLevelTwoSettles() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Société Baobab SA", PaymentChannel.INTERBANK);
    var transferId = createTransfer(account, beneficiary, 12_000_000, PaymentChannel.INTERBANK, newKey())
        .field("id");
    awaitStatus(transferId, "PENDING_APPROVAL");

    assertThat(post("moussa", "/api/approvals/%s/approve".formatted(transferId), Map.of()).status().value())
        .isEqualTo(200);
    assertThat(transferStatus(transferId)).isEqualTo("PENDING_APPROVAL");
    assertThat(post("fatou", "/api/approvals/%s/approve".formatted(transferId), Map.of()).status().value())
        .isEqualTo(200);

    awaitStatus(transferId, "SETTLED");
    awaitBalances(account, 38_000_000, 0);
  }

  @Test
  void scenario4_selfApprovalIsRefusedAndJournaled() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK);
    var transferId = createTransfer(account, beneficiary, 2_000_000, PaymentChannel.INTERBANK, newKey())
        .field("id");
    awaitStatus(transferId, "PENDING_APPROVAL");

    var selfApproval = post("aissatou", "/api/approvals/%s/approve".formatted(transferId), Map.of());

    assertThat(selfApproval.status().value()).isEqualTo(403);
    assertThat(selfApproval.field("code")).isEqualTo("SELF_APPROVAL");
    assertThat(transferStatus(transferId)).isEqualTo("PENDING_APPROVAL");
    var journaled = jdbc.queryForList(
        "SELECT actor FROM approval.refused_attempt WHERE transfer_id = ?::uuid", String.class, transferId);
    assertThat(journaled).containsExactly("aissatou");
  }

  @Test
  void scenario5_insufficientFundsIsRejectedWithoutHold() {
    var account = openAccount(KycLevel.LEVEL_2, 100_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK);

    var transferId = createTransfer(account, beneficiary, 150_000, PaymentChannel.INTERBANK, newKey()).field("id");

    awaitStatus(transferId, "REJECTED");
    assertThat(transfer(transferId).field("rejectionReason")).isEqualTo("INSUFFICIENT_FUNDS");
    assertThat(heldOn(account)).isZero();
    assertThat(journalTypes(transferId)).isEmpty();
  }

  @Test
  void scenario6_dailyLimitIsEnforced() {
    var account = openAccount(KycLevel.LEVEL_1, 1_500_000);
    var beneficiary = knownBeneficiary("Awa Ndiaye", PaymentChannel.MOBILE_MONEY);

    var first = createTransfer(account, beneficiary, 400_000, PaymentChannel.MOBILE_MONEY, newKey()).field("id");
    var second = createTransfer(account, beneficiary, 400_000, PaymentChannel.MOBILE_MONEY, newKey()).field("id");
    awaitStatus(first, "SETTLED");
    awaitStatus(second, "SETTLED");
    var third = createTransfer(account, beneficiary, 400_000, PaymentChannel.MOBILE_MONEY, newKey()).field("id");

    awaitStatus(third, "REJECTED");
    assertThat(transfer(third).field("rejectionReason")).isEqualTo("DAILY_LIMIT_EXCEEDED");
    awaitBalances(account, 700_000, 0);
  }

  @Test
  void scenario7_sanctionsAlertGoesToComplianceThenRejected() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Karim Noirvale", PaymentChannel.INTERBANK);
    var transferId = createTransfer(account, beneficiary, 300_000, PaymentChannel.INTERBANK, newKey()).field("id");

    await().atMost(TIMEOUT).until(() -> complianceCases().stream()
        .anyMatch(c -> transferId.equals(c.get("transferId"))));
    awaitStatus(transferId, "PENDING_APPROVAL");
    assertThat(heldOn(account)).isZero();

    var decision = post("ibrahima", "/api/compliance/cases/%s/reject".formatted(transferId),
        Map.of("comment", "Correspondance confirmée avec la liste"));

    assertThat(decision.status().value()).isEqualTo(200);
    awaitStatus(transferId, "REJECTED");
    assertThat(transfer(transferId).field("rejectionReason")).isEqualTo("COMPLIANCE_REJECTED");
    assertThat(heldOn(account)).isZero();
  }

  @Test
  void scenario7_clearedAlertResumesTheWorkflow() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Karim Noirvale", PaymentChannel.INTERBANK);
    var transferId = createTransfer(account, beneficiary, 300_000, PaymentChannel.INTERBANK, newKey()).field("id");
    await().atMost(TIMEOUT).until(() -> complianceCases().stream()
        .anyMatch(c -> transferId.equals(c.get("transferId"))));

    var decision = post("ibrahima", "/api/compliance/cases/%s/clear".formatted(transferId),
        Map.of("comment", "Homonyme, pièce d'identité vérifiée"));

    assertThat(decision.status().value()).isEqualTo(200);
    awaitStatus(transferId, "SETTLED");
    awaitBalances(account, 49_700_000, 0);
  }

  @Test
  void scenario7_complianceEndpointsAreReservedToAnalysts() {
    assertThat(get("moussa", "/api/compliance/cases").status().value()).isEqualTo(403);
  }

  @Test
  void scenario8_doubleSubmissionWithTheSameKeyCreatesASingleTransfer() throws Exception {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK);
    var key = newKey();
    Callable<Response> submit = () -> createTransfer(account, beneficiary, 150_000, PaymentChannel.INTERBANK, key);

    List<Response> responses;
    try (var executor = Executors.newFixedThreadPool(8)) {
      responses = executor.invokeAll(Collections.nCopies(8, submit)).stream()
          .map(future -> {
            try {
              return future.get();
            } catch (Exception e) {
              throw new IllegalStateException(e);
            }
          })
          .toList();
    }

    assertThat(responses).allSatisfy(r -> assertThat(r.status().is2xxSuccessful()).isTrue());
    assertThat(responses.stream().map(r -> r.field("id")).distinct()).hasSize(1);
    var transferId = responses.getFirst().field("id");
    awaitStatus(transferId, "SETTLED");
    awaitBalances(account, 49_850_000, 0);

    var sameKeyOtherAmount = createTransfer(account, beneficiary, 175_000, PaymentChannel.INTERBANK, key);
    assertThat(sameKeyOtherAmount.status().value()).isEqualTo(422);
  }

  @Test
  void cancellationWhilePendingReleasesTheHold() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK);
    var transferId = createTransfer(account, beneficiary, 2_000_000, PaymentChannel.INTERBANK, newKey())
        .field("id");
    awaitStatus(transferId, "PENDING_APPROVAL");
    awaitBalances(account, 50_000_000, 2_000_000);

    var cancelled = post("aissatou", "/api/transfers/%s/cancel".formatted(transferId), Map.of());

    assertThat(cancelled.field("status")).isEqualTo("CANCELLED");
    awaitBalances(account, 50_000_000, 0);
    var lateApproval = post("moussa", "/api/approvals/%s/approve".formatted(transferId), Map.of());
    assertThat(lateApproval.status().value()).isEqualTo(409);
    assertThat(transferStatus(transferId)).isEqualTo("CANCELLED");
  }
}
