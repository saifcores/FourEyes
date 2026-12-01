-- Comptes internes de la banque (ADR-0003).
INSERT INTO ledger.account (id, number, type, status, created_at) VALUES
  (gen_random_uuid(), 'SN-KORA-900000', 'EQUITY',   'ACTIVE', now()),
  (gen_random_uuid(), 'SN-KORA-900001', 'TRANSIT',  'ACTIVE', now()),
  (gen_random_uuid(), 'SN-KORA-900010', 'CLEARING', 'ACTIVE', now()),
  (gen_random_uuid(), 'SN-KORA-900011', 'CLEARING', 'ACTIVE', now()),
  (gen_random_uuid(), 'SN-KORA-900012', 'CLEARING', 'ACTIVE', now());
