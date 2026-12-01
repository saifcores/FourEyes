package sn.kora.transfers.transfer;

import java.time.Instant;

import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.UserId;

public record BeneficiaryView(
    String id,
    UserId ownerId,
    String name,
    String destination,
    PaymentChannel channel,
    Instant registeredAt) {
}
