package sn.kora.load;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Audit indépendant de l'application : les indicateurs sont recalculés à partir des tables, sans passer par
 * l'API. Le périmètre est celui du run, identifié par le préfixe des clés d'idempotence.
 */
final class Audit implements AutoCloseable {

  record Indicators(
      long transfers,
      long notFinished,
      long forbiddenTransitions,
      long brokenChains,
      long refusedAttempts,
      long approvedByMaker,
      long ledgerMismatches,
      long holdMismatches,
      long accountMismatches,
      long transitBalanceXof,
      long openOrdersXof,
      long settledXof,
      long automatic,
      double medianAutoSeconds,
      double p95AutoSeconds,
      Map<String, Long> byStatus,
      Map<String, Long> byRejectionReason) {

    double automaticRate() {
      return transfers == 0 ? 0 : (double) automatic / transfers;
    }
  }

  private static final String RUN = """
      run AS (SELECT * FROM transfer.transfer WHERE idempotency_key LIKE ?)
      """;

  private static final String ALLOWED = """
      allowed(f, t) AS (VALUES
        (NULL, 'DRAFT'), ('DRAFT', 'SUBMITTED'), ('DRAFT', 'CANCELLED'),
        ('SUBMITTED', 'APPROVED'), ('SUBMITTED', 'PENDING_APPROVAL'), ('SUBMITTED', 'REJECTED'),
        ('PENDING_APPROVAL', 'APPROVED'), ('PENDING_APPROVAL', 'REJECTED'), ('PENDING_APPROVAL', 'CANCELLED'),
        ('APPROVED', 'PROCESSING'),
        ('PROCESSING', 'SETTLED'), ('PROCESSING', 'FAILED'), ('PROCESSING', 'UNKNOWN'),
        ('UNKNOWN', 'SETTLED'), ('UNKNOWN', 'FAILED'))
      """;

  private final Connection connection;
  private final String keyPattern;

  Audit(LoadConfig config, String runId) throws SQLException {
    this.connection = DriverManager.getConnection(config.dbUrl(), config.dbUser(), config.dbPassword());
    this.keyPattern = runId + "-%";
  }

  long notFinished() throws SQLException {
    return count("""
        WITH %s SELECT count(*) FROM run WHERE status NOT IN ('SETTLED', 'FAILED', 'REJECTED', 'CANCELLED')
        """.formatted(RUN));
  }

  Indicators indicators() throws SQLException {
    var forbidden = count("""
        WITH %s, %s
        SELECT count(*) FROM transfer.transition_log l JOIN run ON run.id = l.transfer_id
        WHERE l.accepted AND NOT EXISTS (
          SELECT 1 FROM allowed a WHERE a.f IS NOT DISTINCT FROM l.from_status AND a.t = l.to_status)
        """.formatted(RUN, ALLOWED));
    var brokenChains = count("""
        WITH %s,
        chain AS (
          SELECT l.transfer_id, l.from_status, l.to_status, run.status AS current,
                 lag(l.to_status) OVER (PARTITION BY l.transfer_id ORDER BY l.seq) AS previous,
                 row_number() OVER (PARTITION BY l.transfer_id ORDER BY l.seq DESC) AS from_end
          FROM transfer.transition_log l JOIN run ON run.id = l.transfer_id
          WHERE l.accepted)
        SELECT count(DISTINCT transfer_id) FROM chain
        WHERE from_status IS DISTINCT FROM previous OR (from_end = 1 AND to_status <> current)
        """.formatted(RUN));
    var refused = count("""
        WITH %s
        SELECT (SELECT count(*) FROM transfer.transition_log l JOIN run ON run.id = l.transfer_id
                WHERE NOT l.accepted)
             + (SELECT count(*) FROM approval.refused_attempt a JOIN run ON run.id = a.transfer_id)
        """.formatted(RUN));
    var approvedByMaker = count("""
        WITH %s
        SELECT (SELECT count(*) FROM approval.approval a
                  JOIN approval.approval_request r ON r.id = a.approval_request_id
                  JOIN run ON run.id = r.transfer_id
                WHERE a.approver_id = run.maker_id)
             + (SELECT count(*) FROM transfer.transition_log l JOIN run ON run.id = l.transfer_id
                WHERE l.accepted AND l.to_status = 'APPROVED' AND l.actor = run.maker_id)
        """.formatted(RUN));
    var ledgerMismatches = count("""
        WITH %s,
        journals AS (
          SELECT transfer_id, string_agg(type, ',' ORDER BY type) AS types
          FROM ledger.journal WHERE transfer_id IS NOT NULL GROUP BY transfer_id)
        SELECT count(*) FROM run LEFT JOIN journals j ON j.transfer_id = run.id
        WHERE run.status IN ('SETTLED', 'FAILED', 'REJECTED', 'CANCELLED')
          AND j.types IS DISTINCT FROM CASE run.status
                WHEN 'SETTLED' THEN 'CAPTURE,SETTLEMENT'
                WHEN 'FAILED' THEN 'CAPTURE,REVERSAL'
              END
        """.formatted(RUN));
    var holdMismatches = count("""
        WITH %s
        SELECT count(*) FROM run LEFT JOIN ledger.hold h ON h.transfer_id = run.id
        WHERE (run.status IN ('SETTLED', 'FAILED') AND h.status IS DISTINCT FROM 'CAPTURED')
           OR (run.status IN ('REJECTED', 'CANCELLED') AND h.status IS NOT NULL AND h.status <> 'RELEASED')
        """.formatted(RUN));
    var accountMismatches = count("""
        WITH %s,
        settled AS (
          SELECT debtor_account, sum(amount_xof) AS amount FROM run WHERE status = 'SETTLED'
          GROUP BY debtor_account),
        movements AS (
          SELECT a.number, sum(e.credit_xof - e.debit_xof) AS net
          FROM ledger.ledger_entry e
            JOIN ledger.journal j ON j.id = e.journal_id AND j.type <> 'OPENING'
            JOIN ledger.account a ON a.id = e.account_id
          WHERE a.number IN (SELECT DISTINCT debtor_account FROM run)
          GROUP BY a.number)
        SELECT count(*) FROM (SELECT DISTINCT debtor_account FROM run) d
          LEFT JOIN settled s ON s.debtor_account = d.debtor_account
          LEFT JOIN movements m ON m.number = d.debtor_account
        WHERE coalesce(m.net, 0) <> -coalesce(s.amount, 0)
        """.formatted(RUN));
    var transit = longValue("""
        SELECT coalesce(sum(e.credit_xof - e.debit_xof), 0) FROM ledger.ledger_entry e
          JOIN ledger.account a ON a.id = e.account_id WHERE a.type = 'TRANSIT'
        """, false);
    var openOrders = longValue("""
        SELECT coalesce(sum(amount_xof), 0) FROM settlement.payment_order WHERE status IN ('SENT', 'UNKNOWN')
        """, false);
    var settled = count("WITH %s SELECT coalesce(sum(amount_xof), 0) FROM run WHERE status = 'SETTLED'"
        .formatted(RUN));
    var transfers = count("WITH %s SELECT count(*) FROM run".formatted(RUN));
    var automatic = count("""
        WITH %s
        SELECT count(*) FROM run WHERE NOT EXISTS (
          SELECT 1 FROM transfer.transition_log l
          WHERE l.transfer_id = run.id AND l.accepted AND l.to_status = 'PENDING_APPROVAL')
        """.formatted(RUN));
    var delays = automaticDelays();
    return new Indicators(
        transfers, notFinished(), forbidden, brokenChains, refused, approvedByMaker, ledgerMismatches,
        holdMismatches, accountMismatches, transit, openOrders, settled, automatic, delays[0], delays[1],
        grouped("WITH %s SELECT status, count(*) FROM run GROUP BY status ORDER BY 2 DESC".formatted(RUN)),
        grouped("""
            WITH %s SELECT rejection_reason, count(*) FROM run WHERE rejection_reason IS NOT NULL
            GROUP BY rejection_reason ORDER BY 2 DESC
            """.formatted(RUN)));
  }

  /** Médiane et 95e centile, en secondes, entre la soumission et le règlement des virements automatiques. */
  private double[] automaticDelays() throws SQLException {
    var sql = """
        WITH %s,
        automatic AS (
          SELECT run.id FROM run WHERE run.status = 'SETTLED' AND NOT EXISTS (
            SELECT 1 FROM transfer.transition_log l
            WHERE l.transfer_id = run.id AND l.accepted AND l.to_status = 'PENDING_APPROVAL')),
        delays AS (
          SELECT extract(epoch FROM max(l.at) FILTER (WHERE l.to_status = 'SETTLED')
                                 - min(l.at) FILTER (WHERE l.to_status = 'SUBMITTED')) AS seconds
          FROM transfer.transition_log l JOIN automatic a ON a.id = l.transfer_id
          WHERE l.accepted GROUP BY l.transfer_id)
        SELECT coalesce(percentile_cont(0.5) WITHIN GROUP (ORDER BY seconds), 0),
               coalesce(percentile_cont(0.95) WITHIN GROUP (ORDER BY seconds), 0)
        FROM delays
        """.formatted(RUN);
    try (var statement = connection.prepareStatement(sql)) {
      statement.setString(1, keyPattern);
      try (var result = statement.executeQuery()) {
        result.next();
        return new double[] {result.getDouble(1), result.getDouble(2)};
      }
    }
  }

  private long count(String sql) throws SQLException {
    return longValue(sql, true);
  }

  private long longValue(String sql, boolean scoped) throws SQLException {
    try (var statement = connection.prepareStatement(sql)) {
      if (scoped) {
        statement.setString(1, keyPattern);
      }
      try (var result = statement.executeQuery()) {
        result.next();
        return result.getLong(1);
      }
    }
  }

  private Map<String, Long> grouped(String sql) throws SQLException {
    var values = new LinkedHashMap<String, Long>();
    try (var statement = connection.prepareStatement(sql)) {
      statement.setString(1, keyPattern);
      try (var result = statement.executeQuery()) {
        while (result.next()) {
          values.put(result.getString(1), result.getLong(2));
        }
      }
    }
    return values;
  }

  @Override
  public void close() throws SQLException {
    connection.close();
  }
}
