package sn.kora.transfers.transfer;

import java.util.Map;

import jakarta.annotation.Nullable;

/**
 * Agrégats lus dans le seul schéma {@code transfer} : volumes, taux de traitement automatique
 * (virement jamais passé par {@code PENDING_APPROVAL}) et délai médian de ces virements réglés.
 */
public record TransferIndicators(
    long transfers,
    long automaticTransfers,
    long forbiddenTransitions,
    @Nullable Double medianAutomaticSeconds,
    Map<TransferStatus, Long> volumesByStatus) {

  public double automaticRate() {
    return transfers == 0 ? 0d : (double) automaticTransfers / transfers;
  }
}
