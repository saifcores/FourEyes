package sn.kora.transfers.transfer.domain;

import static sn.kora.transfers.transfer.TransferStatus.APPROVED;
import static sn.kora.transfers.transfer.TransferStatus.CANCELLED;
import static sn.kora.transfers.transfer.TransferStatus.DRAFT;
import static sn.kora.transfers.transfer.TransferStatus.FAILED;
import static sn.kora.transfers.transfer.TransferStatus.PENDING_APPROVAL;
import static sn.kora.transfers.transfer.TransferStatus.PROCESSING;
import static sn.kora.transfers.transfer.TransferStatus.REJECTED;
import static sn.kora.transfers.transfer.TransferStatus.SETTLED;
import static sn.kora.transfers.transfer.TransferStatus.SUBMITTED;
import static sn.kora.transfers.transfer.TransferStatus.UNKNOWN;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import sn.kora.transfers.transfer.TransferStatus;

/** Table des transitions autorisées (docs/state-machine.md). Toute autre transition est interdite. */
public final class TransitionPolicy {

  private static final Map<TransferStatus, Set<TransferStatus>> ALLOWED = new EnumMap<>(TransferStatus.class);

  static {
    for (var status : TransferStatus.values()) {
      ALLOWED.put(status, EnumSet.noneOf(TransferStatus.class));
    }
    ALLOWED.put(DRAFT, EnumSet.of(SUBMITTED, CANCELLED));
    ALLOWED.put(SUBMITTED, EnumSet.of(APPROVED, PENDING_APPROVAL, REJECTED));
    ALLOWED.put(PENDING_APPROVAL, EnumSet.of(APPROVED, REJECTED, CANCELLED));
    ALLOWED.put(APPROVED, EnumSet.of(PROCESSING));
    ALLOWED.put(PROCESSING, EnumSet.of(SETTLED, FAILED, UNKNOWN));
    ALLOWED.put(UNKNOWN, EnumSet.of(SETTLED, FAILED));
  }

  private TransitionPolicy() {
  }

  public static boolean allows(TransferStatus from, TransferStatus to) {
    return ALLOWED.get(from).contains(to);
  }
}
