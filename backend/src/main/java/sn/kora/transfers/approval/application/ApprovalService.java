package sn.kora.transfers.approval.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import sn.kora.transfers.approval.ApprovalApi;
import sn.kora.transfers.approval.ApprovalIndicators;
import sn.kora.transfers.approval.application.ApprovalPorts.ApprovalRequests;
import sn.kora.transfers.approval.application.ApprovalPorts.ApprovalStats;
import sn.kora.transfers.approval.application.ApprovalPorts.RefusedAttempts;
import sn.kora.transfers.approval.domain.ApprovalRefusedException;
import sn.kora.transfers.approval.domain.ApprovalRequest;
import sn.kora.transfers.approval.domain.CheckerRole;
import sn.kora.transfers.approval.domain.RequestStatus;
import sn.kora.transfers.events.ScreeningCompleted;
import sn.kora.transfers.shared.BusinessRuleException;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.TransferApi;
import sn.kora.transfers.transfer.TransferStatus;

@Service
@Transactional
public class ApprovalService implements ApprovalApi {

  private final ApprovalRequests requests;
  private final RefusedAttempts refusedAttempts;
  private final ApprovalStats stats;
  private final TransferApi transfers;
  private final ApprovalProperties properties;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  public ApprovalService(
      ApprovalRequests requests, RefusedAttempts refusedAttempts, ApprovalStats stats, TransferApi transfers,
      ApprovalProperties properties, ApplicationEventPublisher events, Clock clock) {
    this.requests = requests;
    this.refusedAttempts = refusedAttempts;
    this.stats = stats;
    this.transfers = transfers;
    this.properties = properties;
    this.events = events;
    this.clock = clock;
  }

  /**
   * Ouvre la demande à la fin des contrôles ; publie l'approbation automatique ou
   * la demande de validation.
   */
  public void open(ScreeningCompleted screening) {
    if (requests.find(screening.transferId()).isPresent()) {
      return;
    }
    var now = now();
    var level = properties.policy().requiredLevel(screening.amount(), screening.newBeneficiary());
    var request = ApprovalRequest.open(
        screening.transferId(), screening.makerId(), screening.amount(), level, now,
        now.plus(properties.expiration()));
    requests.insert(request);
    publish(request);
  }

  /**
   * Une décision refusée ne modifie pas la demande avant de lever l'exception :
   * la transaction est validée
   * pour conserver la trace de la tentative.
   */
  @Transactional(noRollbackFor = ApprovalRefusedException.class)
  public ApprovalRequest approve(TransferId transferId, UserId approver, Set<CheckerRole> roles, String comment) {
    return decide(transferId, approver, request -> request.approve(approver, roles, comment, now()));
  }

  @Transactional(noRollbackFor = ApprovalRefusedException.class)
  public ApprovalRequest reject(TransferId transferId, UserId approver, Set<CheckerRole> roles, String comment) {
    return decide(transferId, approver, request -> request.reject(approver, roles, comment, now()));
  }

  public void close(TransferId transferId) {
    requests.lock(transferId).ifPresent(request -> {
      request.close(now());
      requests.update(request);
    });
  }

  /**
   * Expire les demandes dont le délai est dépassé ; renvoie le nombre de demandes
   * expirées.
   */
  public int expireOverdue() {
    var now = now();
    var expired = 0;
    for (var transferId : requests.overdue(now, 500)) {
      var request = requests.lock(transferId).orElseThrow();
      if (request.expireIfOverdue(now)) {
        requests.update(request);
        publish(request);
        expired++;
      }
    }
    return expired;
  }

  // Les décisions sont chargées par une seconde requête : sans instantané unique,
  // une demande lue PENDING
  // pourrait arriver avec la décision qui vient de la clore, et annoncer un
  // niveau suivant qui n'existe pas.
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public List<ApprovalRequest> inStatus(RequestStatus status, int limit) {
    return requests.findByStatus(status, limit);
  }

  @Override
  @Transactional(readOnly = true)
  public ApprovalIndicators indicators() {
    return new ApprovalIndicators(stats.pending(), stats.selfApprovals(), stats.refusedSelfApprovals());
  }

  private ApprovalRequest decide(TransferId transferId, UserId approver, Consumer<ApprovalRequest> decision) {
    var request = requests.lock(transferId).orElseThrow(() -> new BusinessRuleException(
        BusinessRuleException.Kind.NOT_FOUND, "NOT_FOUND",
        "Aucune demande d'approbation pour le virement " + transferId));
    if (request.status() == RequestStatus.PENDING && transferIsClosed(transferId)) {
      request.close(now());
      requests.update(request);
    }
    try {
      decision.accept(request);
    } catch (ApprovalRefusedException refused) {
      refusedAttempts.record(transferId, approver, refused.code(), now());
      throw refused;
    }
    requests.update(request);
    publish(request);
    return request;
  }

  private boolean transferIsClosed(TransferId transferId) {
    return transfers.find(transferId)
        .map(transfer -> transfer.status() == TransferStatus.REJECTED || transfer.status() == TransferStatus.CANCELLED)
        .orElse(false);
  }

  private void publish(ApprovalRequest request) {
    request.pullEvents().forEach(events::publishEvent);
  }

  private Instant now() {
    return Instant.now(clock);
  }
}
