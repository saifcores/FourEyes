package sn.kora.transfers.shared;

import java.util.Objects;

/** Identifiant d'un utilisateur authentifié (maker, checker, analyste) ou du système. */
public record UserId(String value) {

  public static final UserId SYSTEM = new UserId("system");

  public UserId {
    Objects.requireNonNull(value, "UserId");
    if (value.isBlank()) {
      throw new IllegalArgumentException("UserId vide");
    }
  }

  public static UserId of(String value) {
    return new UserId(value);
  }

  @Override
  public String toString() {
    return value;
  }
}
