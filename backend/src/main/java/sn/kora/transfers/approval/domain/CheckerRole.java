package sn.kora.transfers.approval.domain;

import sn.kora.transfers.events.ApprovalLevel;

public enum CheckerRole {
  CHECKER_N1,
  CHECKER_N2;

  public static CheckerRole requiredFor(ApprovalLevel level) {
    return switch (level) {
      case N1 -> CHECKER_N1;
      case N2 -> CHECKER_N2;
      case AUTO -> throw new IllegalArgumentException("Aucun checker pour le niveau AUTO");
    };
  }
}
