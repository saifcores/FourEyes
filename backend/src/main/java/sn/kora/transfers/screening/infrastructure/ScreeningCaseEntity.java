package sn.kora.transfers.screening.infrastructure;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import sn.kora.transfers.events.RejectionReason;
import sn.kora.transfers.screening.domain.CaseStatus;
import sn.kora.transfers.screening.domain.ScreeningCase;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

@Entity
@Table(schema = "screening", name = "screening_case")
class ScreeningCaseEntity {

  @Id
  @Column(name = "transfer_id")
  private UUID transferId;

  @Column(name = "maker_id", nullable = false, updatable = false)
  private String makerId;

  @Column(name = "debtor_account", nullable = false, updatable = false)
  private String debtorAccount;

  @Column(name = "amount_xof", nullable = false, updatable = false)
  private long amountXof;

  @Column(name = "beneficiary_name", nullable = false, updatable = false)
  private String beneficiaryName;

  @Column(name = "new_beneficiary", nullable = false, updatable = false)
  private boolean newBeneficiary;

  @Column(name = "business_date", nullable = false, updatable = false)
  private LocalDate businessDate;

  @Column(name = "consumed_limit_xof", nullable = false, updatable = false)
  private long consumedLimitXof;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private CaseStatus status;

  @Enumerated(EnumType.STRING)
  @Column(name = "rejection_reason")
  private RejectionReason rejectionReason;

  @Column(name = "alert_details")
  private String alertDetails;

  @Column(name = "limit_released", nullable = false)
  private boolean limitReleased;

  @Column(name = "reviewer_id")
  private String reviewerId;

  @Column(name = "review_comment")
  private String reviewComment;

  @Column(name = "decided_at")
  private Instant decidedAt;

  protected ScreeningCaseEntity() {
  }

  ScreeningCaseEntity(ScreeningCase screeningCase) {
    transferId = screeningCase.transferId().value();
    makerId = screeningCase.makerId().value();
    debtorAccount = screeningCase.debtorAccount().value();
    amountXof = screeningCase.amount().amountXof();
    beneficiaryName = screeningCase.beneficiaryName();
    newBeneficiary = screeningCase.newBeneficiary();
    businessDate = screeningCase.businessDate();
    consumedLimitXof = screeningCase.consumedLimit().amountXof();
    createdAt = screeningCase.createdAt();
    copyStateFrom(screeningCase);
  }

  void copyStateFrom(ScreeningCase screeningCase) {
    status = screeningCase.status();
    rejectionReason = screeningCase.rejectionReason();
    alertDetails = screeningCase.alertDetails();
    limitReleased = screeningCase.limitReleased();
    reviewerId = screeningCase.reviewerId() == null ? null : screeningCase.reviewerId().value();
    reviewComment = screeningCase.reviewComment();
    decidedAt = screeningCase.decidedAt();
  }

  ScreeningCase toDomain() {
    return ScreeningCase.reconstitute(
        new TransferId(transferId), UserId.of(makerId), AccountNumber.of(debtorAccount), Money.xof(amountXof),
        beneficiaryName, newBeneficiary, businessDate, Money.xof(consumedLimitXof), createdAt, status,
        rejectionReason, alertDetails, limitReleased, reviewerId == null ? null : UserId.of(reviewerId),
        reviewComment, decidedAt);
  }
}
