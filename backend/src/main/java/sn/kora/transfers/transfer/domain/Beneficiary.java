package sn.kora.transfers.transfer.domain;

import java.time.Instant;
import java.util.Objects;

import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.UserId;

/**
 * Bénéficiaire enregistré par un client.
 *
 * @param destination numéro de compte ou de wallet selon le canal
 */
public record Beneficiary(
    String id,
    UserId ownerId,
    String name,
    String destination,
    PaymentChannel channel,
    Instant registeredAt) {

  public Beneficiary {
    Objects.requireNonNull(id);
    Objects.requireNonNull(ownerId);
    Objects.requireNonNull(name);
    Objects.requireNonNull(destination);
    Objects.requireNonNull(channel);
    Objects.requireNonNull(registeredAt);
  }
}
