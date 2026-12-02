package sn.kora.transfers.transfer;

import java.time.Instant;
import java.util.Optional;

import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

public interface TransferApi {

  Optional<TransferView> find(TransferId id);

  /** Volumes et indicateurs de sûreté calculables sans sortir du schéma {@code transfer}. */
  TransferIndicators indicators();

  /**
   * Enregistre un bénéficiaire. {@code registeredAt} permet à la simulation de créer des bénéficiaires
   * « connus », enregistrés avant le délai de carence.
   */
  BeneficiaryView registerBeneficiary(
      UserId ownerId, String name, String destination, PaymentChannel channel, Instant registeredAt);
}
