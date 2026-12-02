package sn.kora.transfers.transfer.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import sn.kora.transfers.events.RejectionReason;
import sn.kora.transfers.events.TransferApproved;
import sn.kora.transfers.events.TransferFundsReleaseRequested;
import sn.kora.transfers.events.TransferRejected;
import sn.kora.transfers.events.TransferSubmitted;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.TransferStatus;

class TransferTests {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final UserId MAKER = UserId.of("aissatou");
  private static final UserId CHECKER = UserId.of("moussa");

  @Test
  void submissionPublishesTheFrozenTransferData() {
    var transfer = draft();

    transfer.submit(MAKER, NOW);

    assertThat(transfer.status()).isEqualTo(TransferStatus.SUBMITTED);
    assertThat(transfer.pullEvents()).singleElement().isInstanceOf(TransferSubmitted.class);
  }

  @Test
  void onlyTheMakerCanSubmitOrCancel() {
    var transfer = draft();

    assertThatThrownBy(() -> transfer.submit(CHECKER, NOW)).isInstanceOf(NotTheMakerException.class);
    assertThatThrownBy(() -> transfer.cancel(CHECKER, NOW)).isInstanceOf(NotTheMakerException.class);
  }

  @Test
  void approvalWaitsForBothTheHoldAndTheDecision() {
    var transfer = submitted();
    transfer.approvalRequired("N1", NOW);

    transfer.approvalGranted(CHECKER, NOW);
    assertThat(transfer.status()).isEqualTo(TransferStatus.PENDING_APPROVAL);

    transfer.fundsReserved(NOW);
    assertThat(transfer.status()).isEqualTo(TransferStatus.APPROVED);
    assertThat(transfer.pullEvents()).singleElement().isInstanceOf(TransferApproved.class);
  }

  @Test
  void replayedReactionsAreIgnored() {
    var transfer = submitted();
    transfer.fundsReserved(NOW);
    transfer.approvalGranted(UserId.SYSTEM, NOW);
    transfer.pullEvents();

    transfer.fundsReserved(NOW);
    transfer.approvalGranted(UserId.SYSTEM, NOW);
    transfer.fundsReservationFailed(RejectionReason.INSUFFICIENT_FUNDS, NOW);

    assertThat(transfer.status()).isEqualTo(TransferStatus.APPROVED);
    assertThat(transfer.pullEvents()).isEmpty();
  }

  @Test
  void aLateHoldOnARejectedTransferAsksForItsRelease() {
    var transfer = submitted();
    transfer.approvalRefused(RejectionReason.APPROVAL_REJECTED, NOW);
    assertThat(transfer.pullEvents()).singleElement().isInstanceOf(TransferRejected.class);

    transfer.fundsReserved(NOW);

    assertThat(transfer.status()).isEqualTo(TransferStatus.REJECTED);
    assertThat(transfer.pullEvents()).singleElement().isInstanceOf(TransferFundsReleaseRequested.class);
  }

  @Test
  void aFinalTransferCannotBeCancelled() {
    var transfer = submitted();
    transfer.screeningBlocked(RejectionReason.DAILY_LIMIT_EXCEEDED, NOW);

    assertThatThrownBy(() -> transfer.cancel(MAKER, NOW)).isInstanceOf(IllegalTransitionException.class);
    assertThat(transfer.rejectionReason()).isEqualTo(RejectionReason.DAILY_LIMIT_EXCEEDED);
  }

  @Test
  void railOutcomeArrivingBeforeTheSendEventStillPassesThroughProcessing() {
    var transfer = approved();

    transfer.paymentSettled(false, NOW);
    transfer.paymentSent(NOW);

    assertThat(transfer.status()).isEqualTo(TransferStatus.SETTLED);
    assertThat(transfer.pullTransitions()).extracting(TransitionRecord::to)
        .containsExactly(TransferStatus.PROCESSING, TransferStatus.SETTLED);
  }

  @Test
  void unknownOutcomeIsResolvedByReconciliation() {
    var transfer = approved();
    transfer.paymentSent(NOW);

    transfer.paymentUnknown("RAIL_TIMEOUT", NOW);
    transfer.paymentFailed("NOT_RECEIVED_BY_RAIL", true, NOW);
    transfer.paymentSettled(true, NOW);

    assertThat(transfer.status()).isEqualTo(TransferStatus.FAILED);
    assertThat(transfer.pullTransitions()).extracting(TransitionRecord::reason)
        .containsExactly(null, "RAIL_TIMEOUT", "RECONCILIATION: NOT_RECEIVED_BY_RAIL");
  }

  private static Transfer approved() {
    var transfer = submitted();
    transfer.fundsReserved(NOW);
    transfer.approvalGranted(UserId.SYSTEM, NOW);
    transfer.pullEvents();
    transfer.pullTransitions();
    return transfer;
  }

  private static Transfer submitted() {
    var transfer = draft();
    transfer.submit(MAKER, NOW);
    transfer.pullEvents();
    return transfer;
  }

  private static Transfer draft() {
    var beneficiary = new Beneficiary(
        "BEN-0042", MAKER, "Moustapha Fall", "SN-BICI-004211", PaymentChannel.INTERBANK,
        NOW.minusSeconds(86_400 * 30));
    return Transfer.draft(
        "key-0001", "fingerprint", MAKER, AccountNumber.of("SN-KORA-000123"), beneficiary,
        Money.xof(150_000), PaymentChannel.INTERBANK, NOW);
  }
}
