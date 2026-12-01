package sn.kora.transfers.transfer;

import java.time.Instant;

import sn.kora.transfers.events.RejectionReason;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

public record TransferView(
    TransferId id,
    UserId makerId,
    AccountNumber debtorAccount,
    String beneficiaryId,
    String beneficiaryName,
    Money amount,
    PaymentChannel channel,
    TransferStatus status,
    RejectionReason rejectionReason,
    Instant createdAt,
    Instant updatedAt) {
}
