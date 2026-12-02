package sn.kora.transfers.screening.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.kora.transfers.events.RejectionReason;
import sn.kora.transfers.events.ScreeningCompleted;
import sn.kora.transfers.events.ScreeningOutcome;
import sn.kora.transfers.events.SuspiciousActivityReported;
import sn.kora.transfers.events.TransferSubmitted;
import sn.kora.transfers.ledger.AccountStatus;
import sn.kora.transfers.ledger.LedgerApi;
import sn.kora.transfers.screening.KycLevel;
import sn.kora.transfers.screening.ScreeningApi;
import sn.kora.transfers.screening.application.ScreeningPorts.AccountProfiles;
import sn.kora.transfers.screening.application.ScreeningPorts.DailyUsage;
import sn.kora.transfers.screening.application.ScreeningPorts.SanctionsList;
import sn.kora.transfers.screening.application.ScreeningPorts.ScreeningCases;
import sn.kora.transfers.screening.domain.AccountProfile;
import sn.kora.transfers.screening.domain.CaseStatus;
import sn.kora.transfers.screening.domain.SanctionsScreener;
import sn.kora.transfers.screening.domain.ScreeningCase;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.BusinessRuleException;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

/**
 * Contrôles automatiques d'un virement soumis, dans l'ordre des règles de décision de l'étude :
 * contrôles bloquants (rejet immédiat), puis signaux sanctions et fraude (revue conformité).
 */
@Service
@Transactional
public class ScreeningService implements ScreeningApi {

  private final AccountProfiles profiles;
  private final SanctionsList sanctions;
  private final DailyUsage dailyUsage;
  private final ScreeningCases cases;
  private final LedgerApi ledger;
  private final ScreeningProperties properties;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  public ScreeningService(
      AccountProfiles profiles, SanctionsList sanctions, DailyUsage dailyUsage, ScreeningCases cases,
      LedgerApi ledger, ScreeningProperties properties, ApplicationEventPublisher events, Clock clock) {
    this.profiles = profiles;
    this.sanctions = sanctions;
    this.dailyUsage = dailyUsage;
    this.cases = cases;
    this.ledger = ledger;
    this.properties = properties;
    this.events = events;
    this.clock = clock;
  }

  @Override
  public void registerAccountProfile(AccountNumber account, UserId ownerId, KycLevel kycLevel) {
    profiles.upsert(new AccountProfile(account, ownerId, kycLevel));
  }

  public void screen(TransferSubmitted transfer) {
    if (cases.find(transfer.transferId()).isPresent()) {
      return;
    }
    var now = now();
    var subject = new ScreeningCase.Subject(
        transfer.transferId(), transfer.makerId(), transfer.debtorAccount(), transfer.amount(),
        transfer.beneficiaryName(), isNew(transfer, now), businessDate(now));
    var screeningCase = decide(transfer, subject, now);
    cases.insert(screeningCase);
    publishOutcome(screeningCase, now);
  }

  public ScreeningCase clear(TransferId transferId, UserId analyst, String comment) {
    var screeningCase = requireCase(transferId);
    var now = now();
    screeningCase.clear(analyst, comment, now);
    cases.update(screeningCase);
    publishOutcome(screeningCase, now);
    return screeningCase;
  }

  public ScreeningCase confirm(TransferId transferId, UserId analyst, String comment) {
    var screeningCase = requireCase(transferId);
    var now = now();
    screeningCase.confirm(analyst, comment, now);
    cases.update(screeningCase);
    publishOutcome(screeningCase, now);
    events.publishEvent(new SuspiciousActivityReported(
        transferId, analyst, screeningCase.alertDetails(), comment, now));
    return screeningCase;
  }

  /** Restitue le plafond consommé par un virement qui n'aboutit pas (rejet, annulation, échec). */
  public void releaseLimit(TransferId transferId) {
    cases.lock(transferId).ifPresent(screeningCase -> screeningCase.releaseLimit().ifPresent(amount -> {
      dailyUsage.restore(screeningCase.debtorAccount(), screeningCase.businessDate(), amount);
      cases.update(screeningCase);
    }));
  }

  @Transactional(readOnly = true)
  public List<ScreeningCase> casesIn(CaseStatus status, int limit) {
    return cases.findByStatus(status, limit);
  }

  @Transactional(readOnly = true)
  public Optional<ScreeningCase> find(TransferId transferId) {
    return cases.find(transferId);
  }

  /** Comptes d'un client avec leurs soldes et l'usage du plafond du jour, pour la saisie d'un virement. */
  @Transactional(readOnly = true)
  public List<AccountOverview> accountsOf(UserId owner, int limit) {
    var today = businessDate(now());
    return profiles.findByOwner(owner, limit).stream()
        .flatMap(profile -> ledger.findAccount(profile.account()).stream().map(account -> new AccountOverview(
            profile, account, properties.dailyLimitFor(profile.kycLevel()),
            dailyUsage.consumed(profile.account(), today))))
        .toList();
  }

  private ScreeningCase decide(TransferSubmitted transfer, ScreeningCase.Subject subject, Instant now) {
    var blocking = blockingFailure(transfer);
    if (blocking.isPresent()) {
      return ScreeningCase.blocked(subject, blocking.get(), now);
    }
    var limit = properties.dailyLimitFor(profiles.find(transfer.debtorAccount()).orElseThrow().kycLevel());
    if (transfer.amount().greaterThan(limit)
        || !dailyUsage.tryConsume(transfer.debtorAccount(), subject.businessDate(), transfer.amount(), limit)) {
      return ScreeningCase.blocked(subject, RejectionReason.DAILY_LIMIT_EXCEEDED, now);
    }
    var alert = alertFor(transfer, now);
    return alert
        .map(details -> ScreeningCase.inReview(subject, transfer.amount(), details, now))
        .orElseGet(() -> ScreeningCase.passed(subject, transfer.amount(), now));
  }

  @Override
  @Transactional(readOnly = true)
  public long casesInReview() {
    return cases.countByStatus(CaseStatus.IN_REVIEW);
  }

  private Optional<RejectionReason> blockingFailure(TransferSubmitted transfer) {
    if (transfer.beneficiaryDestination().equals(transfer.debtorAccount().value())) {
      return Optional.of(RejectionReason.INVALID_FORMAT);
    }
    var profile = profiles.find(transfer.debtorAccount());
    if (profile.isEmpty()) {
      return Optional.of(RejectionReason.UNKNOWN_ACCOUNT);
    }
    if (!profile.get().ownerId().equals(transfer.makerId())) {
      return Optional.of(RejectionReason.ACCOUNT_NOT_OWNED);
    }
    var account = ledger.findAccount(transfer.debtorAccount());
    if (account.isEmpty()) {
      return Optional.of(RejectionReason.UNKNOWN_ACCOUNT);
    }
    if (account.get().status() == AccountStatus.BLOCKED) {
      return Optional.of(RejectionReason.ACCOUNT_BLOCKED);
    }
    if (account.get().availableBalance().lessThan(transfer.amount())) {
      return Optional.of(RejectionReason.INSUFFICIENT_FUNDS);
    }
    return Optional.empty();
  }

  private Optional<String> alertFor(TransferSubmitted transfer, Instant now) {
    var screener = new SanctionsScreener(properties.sanctionsMatchThreshold());
    var match = screener.screen(transfer.beneficiaryName(), sanctions.names());
    if (match.isPresent()) {
      return Optional.of("SANCTIONS : « %s » proche de « %s » (similarité %.2f)"
          .formatted(transfer.beneficiaryName(), match.get().listedName(), match.get().similarity()));
    }
    var beneficiaryAge = Duration.between(transfer.beneficiaryRegisteredAt(), now);
    var freshBeneficiary = beneficiaryAge.compareTo(properties.freshBeneficiaryWindow()) < 0;
    if (freshBeneficiary && !transfer.amount().lessThan(Money.xof(properties.freshBeneficiaryAmountXof()))) {
      return Optional.of("FRAUDE : %s vers un bénéficiaire créé il y a %d min"
          .formatted(transfer.amount(), beneficiaryAge.toMinutes()));
    }
    return Optional.empty();
  }

  private void publishOutcome(ScreeningCase screeningCase, Instant now) {
    var outcome = switch (screeningCase.status()) {
      case PASSED, CLEARED -> ScreeningOutcome.PASSED;
      case BLOCKED, CONFIRMED -> ScreeningOutcome.BLOCKED;
      case IN_REVIEW -> ScreeningOutcome.REVIEW;
    };
    events.publishEvent(new ScreeningCompleted(
        screeningCase.transferId(), outcome, screeningCase.rejectionReason(), screeningCase.makerId(),
        screeningCase.debtorAccount(), screeningCase.amount(), screeningCase.newBeneficiary(),
        screeningCase.status() == CaseStatus.CLEARED, now));
  }

  private ScreeningCase requireCase(TransferId transferId) {
    return cases.lock(transferId).orElseThrow(() -> new BusinessRuleException(
        BusinessRuleException.Kind.NOT_FOUND, "NOT_FOUND", "Dossier de contrôle du virement %s introuvable"
            .formatted(transferId)));
  }

  private boolean isNew(TransferSubmitted transfer, Instant now) {
    return Duration.between(transfer.beneficiaryRegisteredAt(), now).compareTo(properties.newBeneficiaryGracePeriod()) < 0;
  }

  private LocalDate businessDate(Instant now) {
    return LocalDate.ofInstant(now, properties.businessZone());
  }

  private Instant now() {
    return Instant.now(clock);
  }
}
