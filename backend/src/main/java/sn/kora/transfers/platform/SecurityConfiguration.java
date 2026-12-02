package sn.kora.transfers.platform;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Authentification HTTP Basic, sans session. L'identité de l'acteur vient toujours de l'utilisateur
 * authentifié, jamais du corps de la requête (ADR-0005).
 *
 * <p>Les décisions d'approbation ne sont pas filtrées par rôle ici : le module {@code approval} vérifie
 * lui-même les rôles et la séparation des tâches, pour journaliser chaque tentative refusée (scénario 4).
 */
@Configuration
class SecurityConfiguration {

  static final String[] STAFF = {"CHECKER_N1", "CHECKER_N2", "COMPLIANCE", "OPERATIONS"};

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http
        .csrf(csrf -> csrf.disable())
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .httpBasic(Customizer.withDefaults())
        .authorizeHttpRequests(requests -> requests
            .requestMatchers("/actuator/health/**", "/v3/api-docs", "/v3/api-docs/**").permitAll()
            .requestMatchers(HttpMethod.POST, "/api/transfers/**", "/api/beneficiaries/**").hasRole("MAKER")
            .requestMatchers("/api/beneficiaries/**", "/api/accounts/**").hasRole("MAKER")
            .requestMatchers(HttpMethod.GET, "/api/approvals/**").hasAnyRole(STAFF)
            .requestMatchers("/api/compliance/**").hasRole("COMPLIANCE")
            .requestMatchers("/api/settlement/**", "/api/simulation/**").hasRole("OPERATIONS")
            .requestMatchers("/api/**").authenticated()
            .anyRequest().denyAll());
    return http.build();
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return PasswordEncoderFactories.createDelegatingPasswordEncoder();
  }

  @Bean
  UserDetailsService userDetailsService(KoraUsersProperties properties) {
    var users = properties.users().stream()
        .map(user -> User.withUsername(user.username())
            .password(user.password())
            .roles(user.roles().toArray(String[]::new))
            .build())
        .toList();
    // Exposer le seul chargement : en tant que UserDetailsPasswordService, le manager ré-encoderait les mots
    // de passe en BCrypt au premier login, et chaque requête Basic (sans session) paierait un BCrypt.
    return new InMemoryUserDetailsManager(users)::loadUserByUsername;
  }
}
