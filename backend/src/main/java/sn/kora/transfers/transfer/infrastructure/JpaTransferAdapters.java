package sn.kora.transfers.transfer.infrastructure;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;

import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.TransferStatus;
import sn.kora.transfers.transfer.application.BeneficiaryRepository;
import sn.kora.transfers.transfer.application.TransferRepository;
import sn.kora.transfers.transfer.application.TransitionLogRepository;
import sn.kora.transfers.transfer.domain.Beneficiary;
import sn.kora.transfers.transfer.domain.Transfer;
import sn.kora.transfers.transfer.domain.TransitionRecord;

@Repository
class JpaTransferRepository implements TransferRepository {

  private final TransferJpaRepository transfers;
  private final EntityManager entityManager;
  private final JdbcClient jdbc;

  JpaTransferRepository(TransferJpaRepository transfers, EntityManager entityManager, JdbcClient jdbc) {
    this.transfers = transfers;
    this.entityManager = entityManager;
    this.jdbc = jdbc;
  }

  @Override
  public Optional<Transfer> findById(TransferId id) {
    return transfers.findById(id.value()).map(TransferEntity::toDomain);
  }

  @Override
  public Optional<Transfer> lockById(TransferId id) {
    return transfers.lockById(id.value()).map(TransferEntity::toDomain);
  }

  @Override
  public Optional<Transfer> findByIdempotencyKey(String idempotencyKey) {
    return transfers.findByIdempotencyKey(idempotencyKey).map(TransferEntity::toDomain);
  }

  @Override
  public List<Transfer> search(UserId makerId, TransferStatus status, int limit) {
    var maker = makerId == null ? null : makerId.value();
    return transfers.search(maker, status, Limit.of(limit)).stream().map(TransferEntity::toDomain).toList();
  }

  @Override
  public Map<TransferStatus, Long> countByStatus() {
    return jdbc.sql("SELECT status, count(*) AS n FROM transfer.transfer GROUP BY status")
        .query((rs, rowNum) -> Map.entry(TransferStatus.valueOf(rs.getString("status")), rs.getLong("n")))
        .list().stream()
        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
  }

  @Override
  public long countAll() {
    return jdbc.sql("SELECT count(*) FROM transfer.transfer").query(Long.class).single();
  }

  @Override
  public void insert(Transfer transfer) {
    entityManager.persist(TransferEntity.from(transfer));
    entityManager.flush();
  }

  @Override
  public void update(Transfer transfer) {
    transfers.findById(transfer.id().value()).orElseThrow().copyStateFrom(transfer);
  }
}

@Repository
class JpaTransitionLogRepository implements TransitionLogRepository {

  /**
   * Même table que {@link sn.kora.transfers.transfer.domain.TransitionPolicy}. Une transition acceptée hors de
   * cette liste est un indicateur de sûreté, pas une jointure vers un autre schéma.
   */
  private static final String ALLOWED = """
      (from_status IS NULL AND to_status = 'DRAFT')
      OR (from_status = 'DRAFT' AND to_status IN ('SUBMITTED', 'CANCELLED'))
      OR (from_status = 'SUBMITTED' AND to_status IN ('APPROVED', 'PENDING_APPROVAL', 'REJECTED'))
      OR (from_status = 'PENDING_APPROVAL' AND to_status IN ('APPROVED', 'REJECTED', 'CANCELLED'))
      OR (from_status = 'APPROVED' AND to_status = 'PROCESSING')
      OR (from_status = 'PROCESSING' AND to_status IN ('SETTLED', 'FAILED', 'UNKNOWN'))
      OR (from_status = 'UNKNOWN' AND to_status IN ('SETTLED', 'FAILED'))
      """;

  private final TransitionLogJpaRepository log;
  private final EntityManager entityManager;
  private final JdbcClient jdbc;

  JpaTransitionLogRepository(
      TransitionLogJpaRepository log, EntityManager entityManager, JdbcClient jdbc) {
    this.log = log;
    this.entityManager = entityManager;
    this.jdbc = jdbc;
  }

  @Override
  public void append(List<TransitionRecord> records) {
    records.forEach(record -> entityManager.persist(TransitionLogEntity.from(record)));
  }

  @Override
  public List<TransitionRecord> findByTransfer(TransferId transferId) {
    return log.findByTransferIdOrderBySeqAsc(transferId.value()).stream().map(TransitionLogEntity::toDomain).toList();
  }

  @Override
  public long countForbiddenAccepted() {
    return jdbc.sql("SELECT count(*) FROM transfer.transition_log WHERE accepted AND NOT (" + ALLOWED + ")")
        .query(Long.class).single();
  }

  @Override
  public long countAutomatic() {
    return jdbc.sql("""
        SELECT count(*) FROM transfer.transfer t
        WHERE NOT EXISTS (
          SELECT 1 FROM transfer.transition_log l
          WHERE l.transfer_id = t.id AND l.accepted AND l.to_status = 'PENDING_APPROVAL')
        """).query(Long.class).single();
  }

  @Override
  public Double medianAutomaticSeconds() {
    var median = jdbc.sql("""
        WITH automatic AS (
          SELECT t.id FROM transfer.transfer t
          WHERE t.status = 'SETTLED' AND NOT EXISTS (
            SELECT 1 FROM transfer.transition_log l
            WHERE l.transfer_id = t.id AND l.accepted AND l.to_status = 'PENDING_APPROVAL')),
        delays AS (
          SELECT extract(epoch FROM max(l.at) FILTER (WHERE l.to_status = 'SETTLED')
                                 - min(l.at) FILTER (WHERE l.to_status = 'SUBMITTED')) AS seconds
          FROM transfer.transition_log l
          JOIN automatic a ON a.id = l.transfer_id
          WHERE l.accepted
          GROUP BY l.transfer_id)
        SELECT percentile_cont(0.5) WITHIN GROUP (ORDER BY seconds) FROM delays
        """).query(result -> {
          if (!result.next() || result.getObject(1) == null) {
            return Optional.<Double>empty();
          }
          return Optional.of(result.getDouble(1));
        });
    return median.orElse(null);
  }
}

@Repository
class JpaBeneficiaryRepository implements BeneficiaryRepository {

  private final BeneficiaryJpaRepository beneficiaries;
  private final EntityManager entityManager;

  JpaBeneficiaryRepository(BeneficiaryJpaRepository beneficiaries, EntityManager entityManager) {
    this.beneficiaries = beneficiaries;
    this.entityManager = entityManager;
  }

  @Override
  public Optional<Beneficiary> findById(String id) {
    return beneficiaries.findById(id).map(BeneficiaryEntity::toDomain);
  }

  @Override
  public List<Beneficiary> findByOwner(UserId ownerId) {
    return beneficiaries.findByOwnerIdOrderByNameAsc(ownerId.value()).stream()
        .map(BeneficiaryEntity::toDomain).toList();
  }

  @Override
  public void insert(Beneficiary beneficiary) {
    entityManager.persist(BeneficiaryEntity.from(beneficiary));
  }
}
