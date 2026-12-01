package sn.kora.transfers.approval.domain;

import java.time.Instant;

import sn.kora.transfers.events.ApprovalLevel;
import sn.kora.transfers.shared.UserId;

/** Décision d'un checker, à un niveau donné. */
public record Decision(UserId approverId, ApprovalLevel level, Verdict verdict, String comment, Instant decidedAt) {

  public enum Verdict {
    APPROVED,
    REJECTED
  }
}
