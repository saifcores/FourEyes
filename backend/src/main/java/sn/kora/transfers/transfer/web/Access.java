package sn.kora.transfers.transfer.web;

import java.util.Set;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

final class Access {

  private static final Set<String> STAFF =
      Set.of("ROLE_CHECKER_N1", "ROLE_CHECKER_N2", "ROLE_COMPLIANCE", "ROLE_OPERATIONS");

  private Access() {
  }

  /** Le personnel de la banque voit tous les virements ; un client ne voit que les siens. */
  static boolean isStaff(Authentication authentication) {
    return authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).anyMatch(STAFF::contains);
  }
}
