package sn.kora.transfers.transfer.infrastructure;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import sn.kora.transfers.events.RejectionReason;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.TransferStatus;
import sn.kora.transfers.transfer.domain.Beneficiary;
import sn.kora.transfers.transfer.domain.Transfer;

@Entity
@Table(schema = "transfer", name = "transfer")
class TransferEntity {

  @Id
  private UUID id;

  @Column(name = "idempotency_key", nullable = false, unique = true, updatable = false)
  private String idempotencyKey;

  @Column(name = "request_fingerprint", nullable = false, updatable = false)
  private String requestFingerprint;

  @Column(name = "maker_id", nullable = false, updatable = false)
  private String makerId;

  @Column(name = "debtor_account", nullable = false, updatable = false)
  private String debtorAccount;

  @Column(name = "beneficiary_id", nullable = false, updatable = false)
  private String beneficiaryId;

  @Column(name = "beneficiary_name", nullable = false, updatable = false)
  private String beneficiaryName;

  @Column(name = "beneficiary_destination", nullable = false, updatable = false)
  private String beneficiaryDestination;

  @Column(name = "beneficiary_registered_at", nullable = false, updatable = false)
  private Instant beneficiaryRegisteredAt;

  @Column(name = "amount_xof", nullable = false, updatable = false)
  private long amountXof;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  private PaymentChannel channel;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private TransferStatus status;

  @Column(name = "funds_reserved", nullable = false)
  private boolean fundsReserved;

  @Column(name = "approval_granted", nullable = false)
  private boolean approvalGranted;

  @Enumerated(EnumType.STRING)
  @Column(name = "rejection_reason")
  private RejectionReason rejectionReason;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Version
  private long version;

  protected TransferEntity() {
  }

  static TransferEntity from(Transfer transfer) {
    var entity = new TransferEntity();
    entity.id = transfer.id().value();
    entity.idempotencyKey = transfer.idempotencyKey();
    entity.requestFingerprint = transfer.requestFingerprint();
    entity.makerId = transfer.makerId().value();
    entity.debtorAccount = transfer.debtorAccount().value();
    entity.beneficiaryId = transfer.beneficiary().id();
    entity.beneficiaryName = transfer.beneficiary().name();
    entity.beneficiaryDestination = transfer.beneficiary().destination();
    entity.beneficiaryRegisteredAt = transfer.beneficiary().registeredAt();
    entity.amountXof = transfer.amount().amountXof();
    entity.channel = transfer.channel();
    entity.createdAt = transfer.createdAt();
    entity.copyStateFrom(transfer);
    return entity;
  }

  void copyStateFrom(Transfer transfer) {
    status = transfer.status();
    fundsReserved = transfer.isFundsReserved();
    approvalGranted = transfer.isApprovalGranted();
    rejectionReason = transfer.rejectionReason();
    updatedAt = transfer.updatedAt();
  }

  Transfer toDomain() {
    var maker = UserId.of(makerId);
    var beneficiary = new Beneficiary(
        beneficiaryId, maker, beneficiaryName, beneficiaryDestination, channel, beneficiaryRegisteredAt);
    return Transfer.reconstitute(
        new TransferId(id), idempotencyKey, requestFingerprint, maker, AccountNumber.of(debtorAccount),
        beneficiary, Money.xof(amountXof), channel, createdAt, status, fundsReserved, approvalGranted,
        rejectionReason, updatedAt, version);
  }
}
