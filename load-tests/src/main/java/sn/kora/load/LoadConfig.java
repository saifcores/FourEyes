package sn.kora.load;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

/** Paramètres du test de charge, lus dans les variables d'environnement. */
record LoadConfig(
    String apiUrl,
    String railUrl,
    String dbUrl,
    String dbUser,
    String dbPassword,
    int transfers,
    int concurrency,
    long seed,
    Duration drainTimeout,
    Path reportDir) {

  static LoadConfig fromEnvironment(Map<String, String> env) {
    return new LoadConfig(
        env.getOrDefault("API_URL", "http://localhost:8080"),
        env.getOrDefault("RAIL_URL", "http://localhost:8090"),
        env.getOrDefault("DB_URL", "jdbc:postgresql://localhost:5432/kora"),
        env.getOrDefault("DB_USER", "kora"),
        env.getOrDefault("DB_PASSWORD", "kora"),
        Integer.parseInt(env.getOrDefault("TRANSFERS", "10000")),
        Integer.parseInt(env.getOrDefault("CONCURRENCY", "32")),
        Long.parseLong(env.getOrDefault("SEED", "42")),
        Duration.parse(env.getOrDefault("DRAIN_TIMEOUT", "PT10M")),
        Path.of(env.getOrDefault("REPORT_DIR", "reports")));
  }
}
