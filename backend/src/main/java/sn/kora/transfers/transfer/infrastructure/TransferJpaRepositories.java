package sn.kora.transfers.transfer.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import sn.kora.transfers.transfer.TransferStatus;

interface TransferJpaRepository extends JpaRepository<TransferEntity, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select t from TransferEntity t where t.id = :id")
  Optional<TransferEntity> lockById(UUID id);

  Optional<TransferEntity> findByIdempotencyKey(String idempotencyKey);

  @Query("""
      select t from TransferEntity t
      where (:makerId is null or t.makerId = :makerId)
        and (:status is null or t.status = :status)
      order by t.createdAt desc
      """)
  List<TransferEntity> search(String makerId, TransferStatus status, Limit limit);
}

interface TransitionLogJpaRepository extends JpaRepository<TransitionLogEntity, UUID> {

  List<TransitionLogEntity> findByTransferIdOrderBySeqAsc(UUID transferId);
}

interface BeneficiaryJpaRepository extends JpaRepository<BeneficiaryEntity, String> {

  List<BeneficiaryEntity> findByOwnerIdOrderByNameAsc(String ownerId);
}
