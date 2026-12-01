package sn.kora.transfers.screening.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

import sn.kora.transfers.events.RejectionReason;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.BusinessRuleException;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

/** Résultat des contrôles d'un virement et, le cas échéant, de sa revue conformité. */
public final class ScreeningCase {

  private final TransferId transferId;
  private final UserId makerId;
  private final AccountNumber debtorAccount;
  private final Money amount;
  private final String beneficiaryName;
  private final boolean newBeneficiary;
  private final LocalDate businessDate;
  private final Money consumedLimit;
  private final Instant createdAt;
  private CaseStatus status;
  private RejectionReason rejectionReason;
  private String alertDetails;
  private boolean limitReleased;
  private UserId reviewerId;
  private String reviewComment;
  private Instant decidedAt;

  private ScreeningCase(
      TransferId transferId, UserId makerId, AccountNumber debtorAccount, Money amount, String beneficiaryName,
      boolean newBeneficiary, LocalDate businessDate, Money consumedLimit, Instant createdAt, CaseStatus status,
      RejectionReason rejectionReason, String alertDetails, boolean limitReleased, UserId reviewerId,
      String reviewComment, Instant decidedAt) {
    this.transferId = Objects.requireNonNull(transferId);
    this.makerId = Objects.requireNonNull(makerId);
    this.debtorAccount = Objects.requireNonNull(debtorAccount);
    this.amount = Objects.requireNonNull(amount);
    this.beneficiaryName = Objects.requireNonNull(beneficiaryName);
    this.newBeneficiary = newBeneficiary;
    this.businessDate = Objects.requireNonNull(businessDate);
    this.consumedLimit = Objects.requireNonNull(consumedLimit);
    this.createdAt = Objects.requireNonNull(createdAt);
    this.status = Objects.requireNonNull(status);
    this.rejectionReason = rejectionReason;
    this.alertDetails = alertDetails;
    this.limitReleased = limitReleased;
    this.reviewerId = reviewerId;
    this.reviewComment = reviewComment;
    this.decidedAt = decidedAt;
  }

  public record Subject(
      TransferId transferId, UserId makerId, AccountNumber debtorAccount, Money amount, String beneficiaryName,
      boolean newBeneficiary, LocalDate businessDate) {
  }

  public static ScreeningCase blocked(Subject subject, RejectionReason reason, Instant now) {
    return open(subject, Money.ZERO, CaseStatus.BLOCKED, reason, null, now);
  }

  public static ScreeningCase passed(Subject subject, Money consumedLimit, Instant now) {
    return open(subject, consumedLimit, CaseStatus.PASSED, null, null, now);
  }

  public static ScreeningCase inReview(Subject subject, Money consumedLimit, String alertDetails, Instant now) {
    return open(subject, consumedLimit, CaseStatus.IN_REVIEW, null, alertDetails, now);
  }

  private static ScreeningCase open(
      Subject subject, Money consumedLimit, CaseStatus status, RejectionReason reason, String alert, Instant now) {
    return new ScreeningCase(
        subject.transferId(), subject.makerId(), subject.debtorAccount(), subject.amount(), subject.beneficiaryName(),
        subject.newBeneficiary(), subject.businessDate(), consumedLimit, now, status, reason, alert, false,
        null, null, status == CaseStatus.IN_REVIEW ? null : now);
  }

  public static ScreeningCase reconstitute(
      TransferId transferId, UserId makerId, AccountNumber debtorAccount, Money amount, String beneficiaryName,
      boolean newBeneficiary, LocalDate businessDate, Money consumedLimit, Instant createdAt, CaseStatus status,
      RejectionReason rejectionReason, String alertDetails, boolean limitReleased, UserId reviewerId,
      String reviewComment, Instant decidedAt) {
    return new ScreeningCase(
        transferId, makerId, debtorAccount, amount, beneficiaryName, newBeneficiary, businessDate, consumedLimit,
        createdAt, status, rejectionReason, alertDetails, limitReleased, reviewerId, reviewComment, decidedAt);
  }

  public void clear(UserId analyst, String comment, Instant now) {
    review(analyst, comment, now);
    status = CaseStatus.CLEARED;
  }

  public void confirm(UserId analyst, String comment, Instant now) {
    review(analyst, comment, now);
    status = CaseStatus.CONFIRMED;
    rejectionReason = RejectionReason.COMPLIANCE_REJECTED;
  }

  private void review(UserId analyst, String comment, Instant now) {
    if (status != CaseStatus.IN_REVIEW) {
      throw new BusinessRuleException(BusinessRuleException.Kind.CONFLICT, "CASE_ALREADY_DECIDED",
          "Le dossier du virement %s n'est pas en revue (%s)".formatted(transferId, status));
    }
    if (analyst.equals(makerId)) {
      throw new BusinessRuleException(BusinessRuleException.Kind.FORBIDDEN, "SELF_REVIEW",
          "%s ne peut pas revoir son propre virement".formatted(analyst));
    }
    reviewerId = analyst;
    reviewComment = comment;
    decidedAt = now;
  }

  /** Montant de plafond à restituer quand le virement n'aboutit pas, une seule fois. */
  public Optional<Money> releaseLimit() {
    if (limitReleased || consumedLimit.signum() == 0) {
      return Optional.empty();
    }
    limitReleased = true;
    return Optional.of(consumedLimit);
  }

  public TransferId transferId() {
    return transferId;
  }

  public UserId makerId() {
    return makerId;
  }

  public AccountNumber debtorAccount() {
    return debtorAccount;
  }

  public Money amount() {
    return amount;
  }

  public String beneficiaryName() {
    return beneficiaryName;
  }

  public boolean newBeneficiary() {
    return newBeneficiary;
  }

  public LocalDate businessDate() {
    return businessDate;
  }

  public Money consumedLimit() {
    return consumedLimit;
  }

  public Instant createdAt() {
    return createdAt;
  }

  public CaseStatus status() {
    return status;
  }

  public RejectionReason rejectionReason() {
    return rejectionReason;
  }

  public String alertDetails() {
    return alertDetails;
  }

  public boolean limitReleased() {
    return limitReleased;
  }

  public UserId reviewerId() {
    return reviewerId;
  }

  public String reviewComment() {
    return reviewComment;
  }

  public Instant decidedAt() {
    return decidedAt;
  }
}
