package sn.kora.transfers.settlement.infrastructure;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import sn.kora.transfers.settlement.domain.OrderStatus;
import sn.kora.transfers.settlement.domain.PaymentOrder;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;

@Entity
@Table(schema = "settlement", name = "payment_order")
class PaymentOrderEntity {

  @Id
  private UUID id;

  @Column(name = "transfer_id", nullable = false, unique = true, updatable = false)
  private UUID transferId;

  @Column(name = "debtor_account", nullable = false, updatable = false)
  private String debtorAccount;

  @Column(name = "beneficiary_name", nullable = false, updatable = false)
  private String beneficiaryName;

  @Column(nullable = false, updatable = false)
  private String destination;

  @Column(name = "amount_xof", nullable = false, updatable = false)
  private long amountXof;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  private PaymentChannel channel;

  @Column(name = "sent_at", nullable = false, updatable = false)
  private Instant sentAt;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private OrderStatus status;

  @Column(name = "failure_reason")
  private String failureReason;

  @Column(name = "resolved_by_reconciliation", nullable = false)
  private boolean resolvedByReconciliation;

  @Column(name = "resolved_at")
  private Instant resolvedAt;

  @Version
  private long version;

  protected PaymentOrderEntity() {
  }

  PaymentOrderEntity(PaymentOrder order) {
    id = order.id();
    transferId = order.transferId().value();
    debtorAccount = order.debtorAccount().value();
    beneficiaryName = order.beneficiaryName();
    destination = order.destination();
    amountXof = order.amount().amountXof();
    channel = order.channel();
    sentAt = order.sentAt();
    copyStateFrom(order);
  }

  void copyStateFrom(PaymentOrder order) {
    status = order.status();
    failureReason = order.failureReason();
    resolvedByReconciliation = order.resolvedByReconciliation();
    resolvedAt = order.resolvedAt();
  }

  PaymentOrder toDomain() {
    return PaymentOrder.reconstitute(
        id, new TransferId(transferId), AccountNumber.of(debtorAccount), beneficiaryName, destination,
        Money.xof(amountXof), channel, sentAt, status, failureReason, resolvedByReconciliation, resolvedAt);
  }
}
