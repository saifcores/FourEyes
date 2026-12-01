package sn.kora.transfers.approval.domain;

import sn.kora.transfers.shared.BusinessRuleException;

/** Décision refusée par la séparation des tâches ou l'état de la demande ; la tentative est journalisée. */
public class ApprovalRefusedException extends BusinessRuleException {

  public ApprovalRefusedException(Kind kind, String code, String message) {
    super(kind, code, message);
  }

  public static ApprovalRefusedException selfApproval(Object transferId, Object actor) {
    return new ApprovalRefusedException(Kind.FORBIDDEN, "SELF_APPROVAL",
        "%s ne peut pas valider le virement %s qu'il a initié".formatted(actor, transferId));
  }

  public static ApprovalRefusedException missingRole(Object actor, CheckerRole role) {
    return new ApprovalRefusedException(Kind.FORBIDDEN, "MISSING_ROLE",
        "%s n'a pas le rôle %s requis à ce niveau".formatted(actor, role));
  }

  public static ApprovalRefusedException alreadyDecided(Object actor) {
    return new ApprovalRefusedException(Kind.CONFLICT, "ALREADY_DECIDED",
        "%s a déjà validé ce virement : un autre checker doit décider".formatted(actor));
  }

  public static ApprovalRefusedException notPending(Object transferId, RequestStatus status) {
    return new ApprovalRefusedException(Kind.CONFLICT, "NOT_PENDING",
        "La demande d'approbation du virement %s n'est plus en attente (%s)".formatted(transferId, status));
  }
}
