package sn.kora.transfers.approval.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import sn.kora.transfers.approval.domain.ApprovalRequest;
import sn.kora.transfers.approval.domain.RequestStatus;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

public final class ApprovalPorts {

  private ApprovalPorts() {
  }

  public interface ApprovalRequests {

    Optional<ApprovalRequest> find(TransferId transferId);

    Optional<ApprovalRequest> lock(TransferId transferId);

    List<ApprovalRequest> findByStatus(RequestStatus status, int limit);

    List<TransferId> overdue(Instant now, int limit);

    void insert(ApprovalRequest request);

    void update(ApprovalRequest request);
  }

  public interface RefusedAttempts {

    void record(TransferId transferId, UserId actor, String reason, Instant at);
  }

  /** Compteurs du schéma {@code approval}, sans jointure vers un autre module. */
  public interface ApprovalStats {

    long pending();

    long selfApprovals();

    long refusedSelfApprovals();
  }
}
