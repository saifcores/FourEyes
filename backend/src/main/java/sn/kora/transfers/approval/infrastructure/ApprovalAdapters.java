package sn.kora.transfers.approval.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import sn.kora.transfers.approval.application.ApprovalPorts;
import sn.kora.transfers.approval.domain.ApprovalRequest;
import sn.kora.transfers.approval.domain.RequestStatus;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

interface ApprovalRequestJpaRepository extends JpaRepository<ApprovalRequestEntity, UUID> {

  Optional<ApprovalRequestEntity> findByTransferId(UUID transferId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from ApprovalRequestEntity r where r.transferId = :transferId")
  Optional<ApprovalRequestEntity> lockByTransferId(UUID transferId);

  List<ApprovalRequestEntity> findByStatusOrderByCreatedAtAsc(RequestStatus status, Limit limit);

  @Query("""
      select r.transferId from ApprovalRequestEntity r
      where r.status = sn.kora.transfers.approval.domain.RequestStatus.PENDING and r.expiresAt <= :now
      order by r.expiresAt
      """)
  List<UUID> overdue(Instant now, Limit limit);
}

@Repository
class JpaApprovalRequests implements ApprovalPorts.ApprovalRequests {

  private final ApprovalRequestJpaRepository requests;
  private final EntityManager entityManager;

  JpaApprovalRequests(ApprovalRequestJpaRepository requests, EntityManager entityManager) {
    this.requests = requests;
    this.entityManager = entityManager;
  }

  @Override
  public Optional<ApprovalRequest> find(TransferId transferId) {
    return requests.findByTransferId(transferId.value()).map(ApprovalRequestEntity::toDomain);
  }

  @Override
  public Optional<ApprovalRequest> lock(TransferId transferId) {
    return requests.lockByTransferId(transferId.value()).map(ApprovalRequestEntity::toDomain);
  }

  @Override
  public List<ApprovalRequest> findByStatus(RequestStatus status, int limit) {
    return requests.findByStatusOrderByCreatedAtAsc(status, Limit.of(limit)).stream()
        .map(ApprovalRequestEntity::toDomain).toList();
  }

  @Override
  public List<TransferId> overdue(Instant now, int limit) {
    return requests.overdue(now, Limit.of(limit)).stream().map(TransferId::new).toList();
  }

  @Override
  public void insert(ApprovalRequest request) {
    entityManager.persist(new ApprovalRequestEntity(request));
  }

  @Override
  public void update(ApprovalRequest request) {
    requests.findById(request.id()).orElseThrow().copyStateFrom(request);
    entityManager.flush();
  }
}

@Repository
class JdbcRefusedAttempts implements ApprovalPorts.RefusedAttempts {

  private final JdbcClient jdbc;

  JdbcRefusedAttempts(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void record(TransferId transferId, UserId actor, String reason, Instant at) {
    jdbc.sql("""
        INSERT INTO approval.refused_attempt (id, transfer_id, actor, reason, at)
        VALUES (gen_random_uuid(), :transfer, :actor, :reason, :at)
        """)
        .param("transfer", transferId.value())
        .param("actor", actor.value())
        .param("reason", reason)
        .param("at", java.sql.Timestamp.from(at))
        .update();
  }
}

@Repository
class JdbcApprovalStats implements ApprovalPorts.ApprovalStats {

  private final JdbcClient jdbc;

  JdbcApprovalStats(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public long pending() {
    return count("SELECT count(*) FROM approval.approval_request WHERE status = 'PENDING'");
  }

  @Override
  public long selfApprovals() {
    return count("SELECT count(*) FROM approval.approval WHERE approver_id = maker_id");
  }

  @Override
  public long refusedSelfApprovals() {
    return count("SELECT count(*) FROM approval.refused_attempt WHERE reason = 'SELF_APPROVAL'");
  }

  private long count(String sql) {
    return jdbc.sql(sql).query(Long.class).single();
  }
}
