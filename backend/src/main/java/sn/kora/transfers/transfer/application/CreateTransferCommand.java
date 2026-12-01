package sn.kora.transfers.transfer.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.UserId;

/**
 * @param submit {@code false} pour enregistrer un brouillon sans le soumettre
 */
public record CreateTransferCommand(
    String idempotencyKey,
    UserId makerId,
    AccountNumber debtorAccount,
    String beneficiaryId,
    Money amount,
    PaymentChannel channel,
    boolean submit) {

  /** Empreinte du contenu de la requête : une clé réutilisée avec un autre contenu est refusée. */
  public String fingerprint() {
    var canonical = String.join("|",
        makerId.value(), debtorAccount.value(), beneficiaryId, Long.toString(amount.amountXof()),
        channel.name(), Boolean.toString(submit));
    try {
      var digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
