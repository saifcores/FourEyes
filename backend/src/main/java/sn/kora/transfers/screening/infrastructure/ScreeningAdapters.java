package sn.kora.transfers.screening.infrastructure;

import java.time.LocalDate;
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

import sn.kora.transfers.screening.application.ScreeningPorts;
import sn.kora.transfers.screening.domain.AccountProfile;
import sn.kora.transfers.screening.domain.CaseStatus;
import sn.kora.transfers.screening.domain.ScreeningCase;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

interface AccountProfileJpaRepository extends JpaRepository<AccountProfileEntity, String> {

  List<AccountProfileEntity> findByOwnerIdOrderByAccountNumberAsc(String ownerId, Limit limit);
}

interface ScreeningCaseJpaRepository extends JpaRepository<ScreeningCaseEntity, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select c from ScreeningCaseEntity c where c.transferId = :transferId")
  Optional<ScreeningCaseEntity> lock(UUID transferId);

  List<ScreeningCaseEntity> findByStatusOrderByCreatedAtAsc(CaseStatus status, Limit limit);

  long countByStatus(CaseStatus status);
}

@Repository
class JpaAccountProfiles implements ScreeningPorts.AccountProfiles {

  private final AccountProfileJpaRepository profiles;

  JpaAccountProfiles(AccountProfileJpaRepository profiles) {
    this.profiles = profiles;
  }

  @Override
  public Optional<AccountProfile> find(AccountNumber account) {
    return profiles.findById(account.value()).map(AccountProfileEntity::toDomain);
  }

  @Override
  public List<AccountProfile> findByOwner(UserId owner, int limit) {
    return profiles.findByOwnerIdOrderByAccountNumberAsc(owner.value(), Limit.of(limit)).stream()
        .map(AccountProfileEntity::toDomain).toList();
  }

  @Override
  public void upsert(AccountProfile profile) {
    profiles.findById(profile.account().value()).ifPresentOrElse(
        existing -> existing.copyStateFrom(profile),
        () -> profiles.save(new AccountProfileEntity(profile)));
  }
}

@Repository
class JpaScreeningCases implements ScreeningPorts.ScreeningCases {

  private final ScreeningCaseJpaRepository cases;
  private final EntityManager entityManager;

  JpaScreeningCases(ScreeningCaseJpaRepository cases, EntityManager entityManager) {
    this.cases = cases;
    this.entityManager = entityManager;
  }

  @Override
  public Optional<ScreeningCase> find(TransferId transferId) {
    return cases.findById(transferId.value()).map(ScreeningCaseEntity::toDomain);
  }

  @Override
  public Optional<ScreeningCase> lock(TransferId transferId) {
    return cases.lock(transferId.value()).map(ScreeningCaseEntity::toDomain);
  }

  @Override
  public List<ScreeningCase> findByStatus(CaseStatus status, int limit) {
    return cases.findByStatusOrderByCreatedAtAsc(status, Limit.of(limit)).stream()
        .map(ScreeningCaseEntity::toDomain).toList();
  }

  @Override
  public long countByStatus(CaseStatus status) {
    return cases.countByStatus(status);
  }

  @Override
  public void insert(ScreeningCase screeningCase) {
    entityManager.persist(new ScreeningCaseEntity(screeningCase));
  }

  @Override
  public void update(ScreeningCase screeningCase) {
    cases.findById(screeningCase.transferId().value()).orElseThrow().copyStateFrom(screeningCase);
  }
}

@Repository
class JdbcSanctionsList implements ScreeningPorts.SanctionsList {

  private final JdbcClient jdbc;

  JdbcSanctionsList(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<String> names() {
    return jdbc.sql("SELECT name FROM screening.sanctions_entry").query(String.class).list();
  }
}

@Repository
class JdbcDailyUsage implements ScreeningPorts.DailyUsage {

  private final JdbcClient jdbc;

  JdbcDailyUsage(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public boolean tryConsume(AccountNumber account, LocalDate businessDate, Money amount, Money limit) {
    return jdbc.sql("""
        INSERT INTO screening.daily_usage AS u (account_number, business_date, consumed_xof)
        VALUES (:account, :date, :amount)
        ON CONFLICT (account_number, business_date)
        DO UPDATE SET consumed_xof = u.consumed_xof + EXCLUDED.consumed_xof
        WHERE u.consumed_xof + EXCLUDED.consumed_xof <= :limit
        RETURNING consumed_xof
        """)
        .param("account", account.value())
        .param("date", businessDate)
        .param("amount", amount.amountXof())
        .param("limit", limit.amountXof())
        .query(Long.class)
        .optional()
        .isPresent();
  }

  @Override
  public void restore(AccountNumber account, LocalDate businessDate, Money amount) {
    jdbc.sql("""
        UPDATE screening.daily_usage SET consumed_xof = consumed_xof - :amount
        WHERE account_number = :account AND business_date = :date
        """)
        .param("account", account.value())
        .param("date", businessDate)
        .param("amount", amount.amountXof())
        .update();
  }

  @Override
  public Money consumed(AccountNumber account, LocalDate businessDate) {
    return Money.xof(jdbc.sql("""
        SELECT coalesce(sum(consumed_xof), 0) FROM screening.daily_usage
        WHERE account_number = :account AND business_date = :date
        """)
        .param("account", account.value())
        .param("date", businessDate)
        .query(Long.class)
        .single());
  }
}
