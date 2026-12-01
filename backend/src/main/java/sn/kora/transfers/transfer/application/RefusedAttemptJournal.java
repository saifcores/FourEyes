package sn.kora.transfers.transfer.application;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import sn.kora.transfers.transfer.domain.TransitionRecord;

/** Journalise une tentative refusée dans sa propre transaction, pour qu'elle survive au rollback de la commande. */
@Component
class RefusedAttemptJournal {

  private static final Logger log = LoggerFactory.getLogger(RefusedAttemptJournal.class);

  private final TransitionLogRepository transitionLog;

  RefusedAttemptJournal(TransitionLogRepository transitionLog) {
    this.transitionLog = transitionLog;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void record(TransitionRecord attempt) {
    log.warn("Tentative refusée sur le virement {} : {} → {} par {} ({})",
        attempt.transferId(), attempt.from(), attempt.to(), attempt.actor(), attempt.reason());
    transitionLog.append(List.of(attempt));
  }
}
