package sn.kora.transfers.platform;

import java.util.List;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {

  record Me(String username, String displayName, List<String> roles) {
  }

  private final KoraUsersProperties users;

  MeController(KoraUsersProperties users) {
    this.users = users;
  }

  @GetMapping("/api/me")
  Me me(Authentication authentication) {
    var displayName = users.users().stream()
        .filter(user -> user.username().equals(authentication.getName()))
        .map(KoraUsersProperties.User::displayName)
        .findFirst()
        .orElse(authentication.getName());
    var roles = authentication.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .map(authority -> authority.replaceFirst("^ROLE_", ""))
        .sorted()
        .toList();
    return new Me(authentication.getName(), displayName, roles);
  }
}
