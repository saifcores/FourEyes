package sn.kora.transfers.events;

import java.time.Instant;

import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

/** Publié par {@code transfer}. Les données sont immuables à partir de la soumission (ADR-0004). */
public record TransferSubmitted(
    TransferId transferId,
    UserId makerId,
    AccountNumber debtorAccount,
    String beneficiaryId,
    String beneficiaryName,
    String beneficiaryDestination,
    Instant beneficiaryRegisteredAt,
    Money amount,
    PaymentChannel channel,
    Instant occurredAt) implements DomainEvent {
}
