package sn.kora.transfers.ledger.infrastructure;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import sn.kora.transfers.ledger.domain.JournalType;

interface AccountJpaRepository extends JpaRepository<AccountEntity, UUID> {

  @Query("select a from AccountEntity a where a.number = :number")
  Optional<AccountEntity> findByNumber(String number);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from AccountEntity a where a.number = :number")
  Optional<AccountEntity> lockByNumber(String number);
}

interface HoldJpaRepository extends JpaRepository<HoldEntity, UUID> {

  @Query("select h from HoldEntity h where h.transferId = :transferId")
  Optional<HoldEntity> findByTransferId(UUID transferId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select h from HoldEntity h where h.transferId = :transferId")
  Optional<HoldEntity> lockByTransferId(UUID transferId);

  @Query("""
      select coalesce(sum(h.amountXof), 0) from HoldEntity h
      where h.accountId = :accountId and h.status = sn.kora.transfers.ledger.domain.HoldStatus.ACTIVE
      """)
  long activeTotal(UUID accountId);
}

interface JournalJpaRepository extends JpaRepository<JournalEntity, UUID> {

  boolean existsByTransferIdAndType(UUID transferId, JournalType type);
}

interface LedgerEntryJpaRepository extends JpaRepository<LedgerEntryEntity, UUID> {

  @Query("select coalesce(sum(e.creditXof - e.debitXof), 0) from LedgerEntryEntity e where e.accountId = :accountId")
  long bookBalance(UUID accountId);
}
