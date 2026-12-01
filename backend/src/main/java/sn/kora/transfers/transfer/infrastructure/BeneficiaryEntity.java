package sn.kora.transfers.transfer.infrastructure;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.domain.Beneficiary;

@Entity
@Immutable
@Table(schema = "transfer", name = "beneficiary")
class BeneficiaryEntity {

  @Id
  private String id;

  @Column(name = "owner_id", nullable = false)
  private String ownerId;

  @Column(nullable = false)
  private String name;

  @Column(nullable = false)
  private String destination;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private PaymentChannel channel;

  @Column(name = "registered_at", nullable = false)
  private Instant registeredAt;

  protected BeneficiaryEntity() {
  }

  static BeneficiaryEntity from(Beneficiary beneficiary) {
    var entity = new BeneficiaryEntity();
    entity.id = beneficiary.id();
    entity.ownerId = beneficiary.ownerId().value();
    entity.name = beneficiary.name();
    entity.destination = beneficiary.destination();
    entity.channel = beneficiary.channel();
    entity.registeredAt = beneficiary.registeredAt();
    return entity;
  }

  Beneficiary toDomain() {
    return new Beneficiary(id, UserId.of(ownerId), name, destination, channel, registeredAt);
  }
}
