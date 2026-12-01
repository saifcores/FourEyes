package sn.kora.transfers.approval.domain;

import sn.kora.transfers.events.ApprovalLevel;
import sn.kora.transfers.shared.Money;

/**
 * Matrice d'approbation (ADR-0005) : le niveau requis est le plus exigeant des critères applicables.
 *
 * @param autoThreshold S1, seuil de traitement automatique
 * @param doubleApprovalThreshold S2, seuil de double validation
 */
public record ApprovalPolicy(Money autoThreshold, Money doubleApprovalThreshold) {

  public ApprovalLevel requiredLevel(Money amount, boolean newBeneficiary) {
    if (!amount.lessThan(doubleApprovalThreshold)) {
      return ApprovalLevel.N2;
    }
    if (!amount.lessThan(autoThreshold) || newBeneficiary) {
      return ApprovalLevel.N1;
    }
    return ApprovalLevel.AUTO;
  }
}
