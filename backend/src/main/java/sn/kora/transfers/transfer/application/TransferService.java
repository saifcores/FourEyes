package sn.kora.transfers.transfer.application;

import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import sn.kora.transfers.shared.BusinessRuleException;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.BeneficiaryView;
import sn.kora.transfers.transfer.TransferApi;
import sn.kora.transfers.transfer.TransferIndicators;
import sn.kora.transfers.transfer.TransferStatus;
import sn.kora.transfers.transfer.TransferView;
import sn.kora.transfers.transfer.domain.Beneficiary;
import sn.kora.transfers.transfer.domain.IllegalTransitionException;
import sn.kora.transfers.transfer.domain.NotTheMakerException;
import sn.kora.transfers.transfer.domain.Transfer;
import sn.kora.transfers.transfer.domain.TransitionRecord;

@Service
public class TransferService implements TransferApi {

  private static final Logger log = LoggerFactory.getLogger(TransferService.class);

  private final TransferRepository transfers;
  private final BeneficiaryRepository beneficiaries;
  private final TransitionLogRepository transitionLog;
  private final RefusedAttemptJournal refusedAttempts;
  private final ApplicationEventPublisher events;
  private final TransactionTemplate transaction;
  private final Clock clock;

  public TransferService(
      TransferRepository transfers, BeneficiaryRepository beneficiaries, TransitionLogRepository transitionLog,
      RefusedAttemptJournal refusedAttempts, ApplicationEventPublisher events,
      PlatformTransactionManager transactionManager, Clock clock) {
    this.transfers = transfers;
    this.beneficiaries = beneficiaries;
    this.transitionLog = transitionLog;
    this.refusedAttempts = refusedAttempts;
    this.events = events;
    this.transaction = new TransactionTemplate(transactionManager);
    this.clock = clock;
  }

  // Commandes des acteurs

  /**
   * Crée (et par défaut soumet) un virement. Deux appels avec la même clé et le même contenu renvoient
   * le même virement, y compris s'ils arrivent en même temps : le second bute sur la contrainte d'unicité.
   */
  public TransferView create(CreateTransferCommand command) {
    var existing = replayOf(command);
    if (existing.isPresent()) {
      return existing.get();
    }
    try {
      return transaction.execute(status -> createNew(command));
    } catch (DataIntegrityViolationException duplicate) {
      return replayOf(command).orElseThrow(() -> duplicate);
    }
  }

  @Transactional
  public TransferView submit(TransferId id, UserId actor) {
    return command(id, actor, TransferStatus.SUBMITTED, transfer -> transfer.submit(actor, now()));
  }

  @Transactional
  public TransferView cancel(TransferId id, UserId actor) {
    return command(id, actor, TransferStatus.CANCELLED, transfer -> transfer.cancel(actor, now()));
  }

  // Réactions aux événements

  @Transactional
  public void react(TransferId id, Consumer<Transfer> reaction) {
    var transfer = transfers.lockById(id).orElseThrow(() -> new TransferNotFoundException("Virement " + id));
    try {
      reaction.accept(transfer);
    } catch (IllegalTransitionException refused) {
      log.error("Réaction refusée par la machine à états", refused);
      refusedAttempts.record(new TransitionRecord(
          id, refused.from(), refused.to(), UserId.SYSTEM, refused.code(), false, now()));
      return;
    }
    save(transfer);
  }

  // Lecture

  @Override
  @Transactional(readOnly = true)
  public Optional<TransferView> find(TransferId id) {
    return transfers.findById(id).map(TransferService::viewOf);
  }

  @Transactional(readOnly = true)
  public List<TransferView> search(UserId makerId, TransferStatus status, int limit) {
    return transfers.search(makerId, status, limit).stream().map(TransferService::viewOf).toList();
  }

  @Transactional(readOnly = true)
  public List<TransitionRecord> history(TransferId id) {
    return transitionLog.findByTransfer(id);
  }

  @Override
  @Transactional(readOnly = true)
  public TransferIndicators indicators() {
    return new TransferIndicators(
        transfers.countAll(), transitionLog.countAutomatic(), transitionLog.countForbiddenAccepted(),
        transitionLog.medianAutomaticSeconds(), transfers.countByStatus());
  }

  @Override
  @Transactional
  public BeneficiaryView registerBeneficiary(
      UserId ownerId, String name, String destination, PaymentChannel channel, Instant registeredAt) {
    var id = "BEN-" + HexFormat.of().withUpperCase().toHexDigits(ThreadLocalRandom.current().nextInt());
    var beneficiary = new Beneficiary(id, ownerId, name.strip(), destination.strip(), channel, registeredAt);
    beneficiaries.insert(beneficiary);
    return viewOf(beneficiary);
  }

  @Transactional(readOnly = true)
  public List<BeneficiaryView> beneficiariesOf(UserId ownerId) {
    return beneficiaries.findByOwner(ownerId).stream().map(TransferService::viewOf).toList();
  }

  private TransferView createNew(CreateTransferCommand command) {
    var beneficiary = beneficiaries.findById(command.beneficiaryId())
        .filter(candidate -> candidate.ownerId().equals(command.makerId()))
        .orElseThrow(() -> new TransferNotFoundException("Bénéficiaire " + command.beneficiaryId()));
    if (beneficiary.channel() != command.channel()) {
      throw new BusinessRuleException(BusinessRuleException.Kind.UNPROCESSABLE, "CHANNEL_MISMATCH",
          "Le bénéficiaire %s est joignable par %s, pas par %s"
              .formatted(beneficiary.id(), beneficiary.channel(), command.channel()));
    }
    var now = now();
    var transfer = Transfer.draft(
        command.idempotencyKey(), command.fingerprint(), command.makerId(), command.debtorAccount(),
        beneficiary, command.amount(), command.channel(), now);
    if (command.submit()) {
      transfer.submit(command.makerId(), now);
    }
    transfers.insert(transfer);
    transitionLog.append(transfer.pullTransitions());
    transfer.pullEvents().forEach(events::publishEvent);
    return viewOf(transfer);
  }

  private Optional<TransferView> replayOf(CreateTransferCommand command) {
    return transaction.execute(status -> transfers.findByIdempotencyKey(command.idempotencyKey()).map(found -> {
      if (!found.requestFingerprint().equals(command.fingerprint())) {
        throw new IdempotencyKeyReusedException(command.idempotencyKey());
      }
      return viewOf(found);
    }));
  }

  private TransferView command(TransferId id, UserId actor, TransferStatus target, Consumer<Transfer> action) {
    var transfer = transfers.lockById(id).orElseThrow(() -> new TransferNotFoundException("Virement " + id));
    var from = transfer.status();
    try {
      action.accept(transfer);
    } catch (IllegalTransitionException | NotTheMakerException refused) {
      refusedAttempts.record(new TransitionRecord(id, from, target, actor, refused.code(), false, now()));
      throw refused;
    }
    save(transfer);
    return viewOf(transfer);
  }

  private void save(Transfer transfer) {
    transfers.update(transfer);
    transitionLog.append(transfer.pullTransitions());
    transfer.pullEvents().forEach(events::publishEvent);
  }

  private Instant now() {
    return Instant.now(clock);
  }

  private static TransferView viewOf(Transfer transfer) {
    return new TransferView(
        transfer.id(), transfer.makerId(), transfer.debtorAccount(), transfer.beneficiary().id(),
        transfer.beneficiary().name(), transfer.amount(), transfer.channel(), transfer.status(),
        transfer.rejectionReason(), transfer.createdAt(), transfer.updatedAt());
  }

  private static BeneficiaryView viewOf(Beneficiary beneficiary) {
    return new BeneficiaryView(
        beneficiary.id(), beneficiary.ownerId(), beneficiary.name(), beneficiary.destination(),
        beneficiary.channel(), beneficiary.registeredAt());
  }
}
