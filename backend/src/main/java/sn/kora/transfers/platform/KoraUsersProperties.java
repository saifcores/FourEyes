package sn.kora.transfers.platform;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Utilisateurs fictifs de la simulation. Les mots de passe suivent le format de {@code DelegatingPasswordEncoder}. */
@ConfigurationProperties("kora")
public record KoraUsersProperties(List<User> users) {

  public record User(String username, String password, String displayName, List<String> roles) {
  }
}
