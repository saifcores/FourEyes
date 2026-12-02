package sn.kora.transfers.transfer.application;

import java.util.List;

import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.transfer.domain.TransitionRecord;

public interface TransitionLogRepository {

  void append(List<TransitionRecord> records);

  List<TransitionRecord> findByTransfer(TransferId transferId);

  /** Transitions acceptées absentes de la table autorisée. */
  long countForbiddenAccepted();

  /** Virements sans transition acceptée vers {@code PENDING_APPROVAL}. */
  long countAutomatic();

  /** Médiane, en secondes, entre {@code SUBMITTED} et {@code SETTLED} pour les virements automatiques réglés. */
  Double medianAutomaticSeconds();
}
