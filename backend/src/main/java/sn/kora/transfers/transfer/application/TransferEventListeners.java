package sn.kora.transfers.transfer.application;

import java.time.Clock;
import java.time.Instant;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import sn.kora.transfers.events.ApprovalDecided;
import sn.kora.transfers.events.ApprovalRequired;
import sn.kora.transfers.events.FundsReservationFailed;
import sn.kora.transfers.events.FundsReserved;
import sn.kora.transfers.events.PaymentFailed;
import sn.kora.transfers.events.PaymentOrderSent;
import sn.kora.transfers.events.PaymentSettled;
import sn.kora.transfers.events.PaymentUnknown;
import sn.kora.transfers.events.RejectionReason;
import sn.kora.transfers.events.ScreeningCompleted;

@Component
class TransferEventListeners {

  private final TransferService transfers;
  private final Clock clock;

  TransferEventListeners(TransferService transfers, Clock clock) {
    this.transfers = transfers;
    this.clock = clock;
  }

  @ApplicationModuleListener
  void on(ScreeningCompleted event) {
    switch (event.outcome()) {
      case BLOCKED -> transfers.react(event.transferId(),
          transfer -> transfer.screeningBlocked(event.rejectionReason(), now()));
      case REVIEW -> transfers.react(event.transferId(), transfer -> transfer.complianceReviewRequired(now()));
      case PASSED -> { }
    }
  }

  @ApplicationModuleListener
  void on(FundsReserved event) {
    transfers.react(event.transferId(), transfer -> transfer.fundsReserved(now()));
  }

  @ApplicationModuleListener
  void on(FundsReservationFailed event) {
    transfers.react(event.transferId(),
        transfer -> transfer.fundsReservationFailed(event.reason().toRejectionReason(), now()));
  }

  @ApplicationModuleListener
  void on(ApprovalRequired event) {
    transfers.react(event.transferId(), transfer -> transfer.approvalRequired(event.requiredLevel().name(), now()));
  }

  @ApplicationModuleListener
  void on(ApprovalDecided event) {
    switch (event.outcome()) {
      case APPROVED -> transfers.react(event.transferId(),
          transfer -> transfer.approvalGranted(event.decidedBy(), now()));
      case REJECTED -> transfers.react(event.transferId(),
          transfer -> transfer.approvalRefused(RejectionReason.APPROVAL_REJECTED, now()));
      case EXPIRED -> transfers.react(event.transferId(),
          transfer -> transfer.approvalRefused(RejectionReason.APPROVAL_EXPIRED, now()));
    }
  }

  @ApplicationModuleListener
  void on(PaymentOrderSent event) {
    transfers.react(event.transferId(), transfer -> transfer.paymentSent(now()));
  }

  @ApplicationModuleListener
  void on(PaymentSettled event) {
    transfers.react(event.transferId(), transfer -> transfer.paymentSettled(event.byReconciliation(), now()));
  }

  @ApplicationModuleListener
  void on(PaymentFailed event) {
    transfers.react(event.transferId(),
        transfer -> transfer.paymentFailed(event.reason(), event.byReconciliation(), now()));
  }

  @ApplicationModuleListener
  void on(PaymentUnknown event) {
    transfers.react(event.transferId(), transfer -> transfer.paymentUnknown(event.cause(), now()));
  }

  private Instant now() {
    return Instant.now(clock);
  }
}
