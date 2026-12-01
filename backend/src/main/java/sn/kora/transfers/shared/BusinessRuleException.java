package sn.kora.transfers.shared;

/** Refus d'une commande pour une raison métier, avec un code stable exposé par l'API. */
public class BusinessRuleException extends RuntimeException {

  public enum Kind {
    NOT_FOUND,
    FORBIDDEN,
    CONFLICT,
    UNPROCESSABLE
  }

  private final Kind kind;
  private final String code;

  public BusinessRuleException(Kind kind, String code, String message) {
    super(message);
    this.kind = kind;
    this.code = code;
  }

  public Kind kind() {
    return kind;
  }

  public String code() {
    return code;
  }
}
