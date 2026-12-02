package sn.kora.transfers.transfer.infrastructure;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.EntityManager;

import org.springframework.data.domain.Limit;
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

  JpaTransferRepository(TransferJpaRepository transfers, EntityManager entityManager) {
    this.transfers = transfers;
    this.entityManager = entityManager;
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

  private final TransitionLogJpaRepository log;
  private final EntityManager entityManager;

  JpaTransitionLogRepository(TransitionLogJpaRepository log, EntityManager entityManager) {
    this.log = log;
    this.entityManager = entityManager;
  }

  @Override
  public void append(List<TransitionRecord> records) {
    records.forEach(record -> entityManager.persist(TransitionLogEntity.from(record)));
  }

  @Override
  public List<TransitionRecord> findByTransfer(TransferId transferId) {
    return log.findByTransferIdOrderBySeqAsc(transferId.value()).stream().map(TransitionLogEntity::toDomain).toList();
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
