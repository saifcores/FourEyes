package sn.kora.transfers.events;

import java.time.Instant;

import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;

/** Publié par {@code transfer} quand les fonds sont réservés et l'approbation finale obtenue. */
public record TransferApproved(
    TransferId transferId,
    AccountNumber debtorAccount,
    String beneficiaryName,
    String beneficiaryDestination,
    Money amount,
    PaymentChannel channel,
    Instant occurredAt) implements DomainEvent {
}
