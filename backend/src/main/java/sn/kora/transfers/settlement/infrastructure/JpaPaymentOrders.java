package sn.kora.transfers.settlement.infrastructure;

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
import org.springframework.stereotype.Repository;

import sn.kora.transfers.settlement.application.SettlementPorts;
import sn.kora.transfers.settlement.domain.OrderStatus;
import sn.kora.transfers.settlement.domain.PaymentOrder;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;

interface PaymentOrderJpaRepository extends JpaRepository<PaymentOrderEntity, UUID> {

  Optional<PaymentOrderEntity> findByTransferId(UUID transferId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select o from PaymentOrderEntity o where o.transferId = :transferId")
  Optional<PaymentOrderEntity> lockByTransferId(UUID transferId);

  List<PaymentOrderEntity> findByStatusOrderBySentAtDesc(OrderStatus status, Limit limit);

  @Query("""
      select o.transferId from PaymentOrderEntity o
      where o.status in (sn.kora.transfers.settlement.domain.OrderStatus.SENT,
                         sn.kora.transfers.settlement.domain.OrderStatus.UNKNOWN)
        and o.sentAt < :sentBefore
      order by o.sentAt
      """)
  List<UUID> awaitingResolution(Instant sentBefore, Limit limit);

  @Query("""
      select coalesce(sum(o.amountXof), 0) from PaymentOrderEntity o
      where o.status in (sn.kora.transfers.settlement.domain.OrderStatus.SENT,
                         sn.kora.transfers.settlement.domain.OrderStatus.UNKNOWN)
      """)
  long openTotal();

  long countByStatus(OrderStatus status);
}

@Repository
class JpaPaymentOrders implements SettlementPorts.PaymentOrders {

  private final PaymentOrderJpaRepository orders;
  private final EntityManager entityManager;

  JpaPaymentOrders(PaymentOrderJpaRepository orders, EntityManager entityManager) {
    this.orders = orders;
    this.entityManager = entityManager;
  }

  @Override
  public Optional<PaymentOrder> find(TransferId transferId) {
    return orders.findByTransferId(transferId.value()).map(PaymentOrderEntity::toDomain);
  }

  @Override
  public Optional<PaymentOrder> lock(TransferId transferId) {
    return orders.lockByTransferId(transferId.value()).map(PaymentOrderEntity::toDomain);
  }

  @Override
  public List<PaymentOrder> findByStatus(OrderStatus status, int limit) {
    return orders.findByStatusOrderBySentAtDesc(status, Limit.of(limit)).stream()
        .map(PaymentOrderEntity::toDomain).toList();
  }

  @Override
  public List<TransferId> awaitingResolution(Instant sentBefore, int limit) {
    return orders.awaitingResolution(sentBefore, Limit.of(limit)).stream().map(TransferId::new).toList();
  }

  @Override
  public Money openTotal() {
    return Money.xof(orders.openTotal());
  }

  @Override
  public long countByStatus(OrderStatus status) {
    return orders.countByStatus(status);
  }

  @Override
  public void insert(PaymentOrder order) {
    entityManager.persist(new PaymentOrderEntity(order));
    entityManager.flush();
  }

  @Override
  public void update(PaymentOrder order) {
    orders.findById(order.id()).orElseThrow().copyStateFrom(order);
    entityManager.flush();
  }
}
