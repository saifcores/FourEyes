package sn.kora.transfers.settlement.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import sn.kora.transfers.events.TransferApproved;
import sn.kora.transfers.ledger.LedgerApi;
import sn.kora.transfers.settlement.SettlementApi;
import sn.kora.transfers.settlement.SettlementSnapshot;
import sn.kora.transfers.settlement.application.SettlementPorts.PaymentOrders;
import sn.kora.transfers.settlement.application.SettlementPorts.PaymentRail;
import sn.kora.transfers.settlement.domain.OrderStatus;
import sn.kora.transfers.settlement.domain.PaymentOrder;
import sn.kora.transfers.settlement.domain.RailOutcome;
import sn.kora.transfers.shared.TransferId;

/**
 * Envoi des ordres au rail et réconciliation (ADR-0006). Aucune transaction n'est ouverte pendant un appel
 * au rail : l'ordre {@code SENT} est validé avant l'appel, le résultat est enregistré après.
 */
@Service
public class SettlementService implements SettlementApi {

  private static final Logger log = LoggerFactory.getLogger(SettlementService.class);
  private static final int RECONCILIATION_BATCH = 500;

  private final PaymentOrders orders;
  private final PaymentRail rail;
  private final LedgerApi ledger;
  private final SettlementProperties properties;
  private final ApplicationEventPublisher events;
  private final TransactionTemplate transaction;
  private final Clock clock;

  public SettlementService(
      PaymentOrders orders, PaymentRail rail, LedgerApi ledger, SettlementProperties properties,
      ApplicationEventPublisher events, PlatformTransactionManager transactionManager, Clock clock) {
    this.orders = orders;
    this.rail = rail;
    this.ledger = ledger;
    this.properties = properties;
    this.events = events;
    this.transaction = new TransactionTemplate(transactionManager);
    this.clock = clock;
  }

  /** Envoie l'ordre d'un virement approuvé. Un virement dont l'ordre existe déjà n'est jamais renvoyé. */
  public void execute(TransferApproved approved) {
    var order = registerSent(approved);
    if (order.isEmpty()) {
      return;
    }
    var outcome = rail.send(order.get());
    transaction.executeWithoutResult(status -> orders.lock(approved.transferId()).ifPresent(current -> {
      current.recordSendOutcome(outcome, now());
      save(current);
    }));
  }

  /**
   * Interroge le rail pour chaque ordre resté sans résultat (timeout, ou réponse jamais enregistrée) et
   * applique le statut obtenu. Un ordre n'est jamais renvoyé.
   */
  public ReconciliationReport reconcile() {
    var ranAt = now();
    var candidates = transaction.execute(
        status -> orders.awaitingResolution(ranAt.minus(properties.reconciliationGracePeriod()), RECONCILIATION_BATCH));
    var settled = 0;
    var failed = 0;
    for (var transferId : candidates) {
      var resolved = reconcileOne(transferId);
      if (resolved == OrderStatus.SETTLED) {
        settled++;
      } else if (resolved == OrderStatus.FAILED) {
        failed++;
      }
    }
    var resolvedSettled = settled;
    var resolvedFailed = failed;
    var report = transaction.execute(status -> new ReconciliationReport(
        ranAt, candidates.size(), resolvedSettled, resolvedFailed, candidates.size() - resolvedSettled - resolvedFailed,
        ledger.transitBalance(), orders.openTotal()));
    if (!candidates.isEmpty()) {
      log.info("Réconciliation : {} ordres interrogés, {} réglés, {} échoués, {} toujours ouverts",
          report.checked(), report.settled(), report.failed(), report.stillOpen());
    }
    return report;
  }

  public Optional<PaymentOrder> find(TransferId transferId) {
    return transaction.execute(status -> orders.find(transferId));
  }

  public List<PaymentOrder> inStatus(OrderStatus status, int limit) {
    return transaction.execute(tx -> orders.findByStatus(status, limit));
  }

  @Override
  public SettlementSnapshot snapshot() {
    return transaction.execute(status -> new SettlementSnapshot(
        orders.countByStatus(OrderStatus.UNKNOWN), ledger.transitBalance(), orders.openTotal()));
  }

  private Optional<PaymentOrder> registerSent(TransferApproved approved) {
    try {
      return transaction.execute(status -> {
        if (orders.find(approved.transferId()).isPresent()) {
          return Optional.<PaymentOrder>empty();
        }
        var order = PaymentOrder.send(
            approved.transferId(), approved.debtorAccount(), approved.beneficiaryName(),
            approved.beneficiaryDestination(), approved.amount(), approved.channel(), now());
        orders.insert(order);
        publish(order);
        return Optional.of(order);
      });
    } catch (DataIntegrityViolationException alreadyRegistered) {
      return Optional.empty();
    }
  }

  private OrderStatus reconcileOne(TransferId transferId) {
    var order = transaction.execute(status -> orders.find(transferId)).orElseThrow();
    if (order.status().isFinal()) {
      return null;
    }
    RailOutcome outcome = rail.status(order);
    return transaction.execute(status -> {
      var current = orders.lock(transferId).orElseThrow();
      var before = current.status();
      current.reconcile(outcome, now());
      save(current);
      return current.status() == before ? null : current.status();
    });
  }

  private void save(PaymentOrder order) {
    orders.update(order);
    publish(order);
  }

  private void publish(PaymentOrder order) {
    order.pullEvents().forEach(events::publishEvent);
  }

  private Instant now() {
    return Instant.now(clock);
  }
}
