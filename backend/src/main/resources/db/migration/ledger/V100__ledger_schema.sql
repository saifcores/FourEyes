CREATE SCHEMA IF NOT EXISTS ledger;

CREATE TABLE ledger.account (
  id         uuid PRIMARY KEY,
  number     varchar(32) NOT NULL UNIQUE,
  type       varchar(16) NOT NULL CHECK (type IN ('CUSTOMER', 'EQUITY', 'TRANSIT', 'CLEARING')),
  status     varchar(16) NOT NULL CHECK (status IN ('ACTIVE', 'BLOCKED')),
  created_at timestamptz NOT NULL
);

CREATE TABLE ledger.hold (
  id          uuid PRIMARY KEY,
  transfer_id uuid        NOT NULL UNIQUE,
  account_id  uuid        NOT NULL REFERENCES ledger.account (id),
  amount_xof  bigint      NOT NULL CHECK (amount_xof > 0),
  status      varchar(16) NOT NULL CHECK (status IN ('ACTIVE', 'CAPTURED', 'RELEASED')),
  created_at  timestamptz NOT NULL,
  updated_at  timestamptz NOT NULL
);

CREATE INDEX hold_active_by_account ON ledger.hold (account_id) WHERE status = 'ACTIVE';

CREATE TABLE ledger.journal (
  id          uuid PRIMARY KEY,
  type        varchar(16) NOT NULL CHECK (type IN ('OPENING', 'CAPTURE', 'SETTLEMENT', 'REVERSAL')),
  transfer_id uuid,
  posted_at   timestamptz NOT NULL,
  CONSTRAINT journal_one_per_transfer_and_type UNIQUE (transfer_id, type),
  CONSTRAINT journal_opening_has_no_transfer CHECK ((type = 'OPENING') = (transfer_id IS NULL))
);

CREATE TABLE ledger.ledger_entry (
  id         uuid PRIMARY KEY,
  journal_id uuid        NOT NULL REFERENCES ledger.journal (id),
  account_id uuid        NOT NULL REFERENCES ledger.account (id),
  debit_xof  bigint      NOT NULL DEFAULT 0 CHECK (debit_xof >= 0),
  credit_xof bigint      NOT NULL DEFAULT 0 CHECK (credit_xof >= 0),
  at         timestamptz NOT NULL,
  CONSTRAINT ledger_entry_debit_xor_credit CHECK ((debit_xof > 0) <> (credit_xof > 0))
);

CREATE INDEX ledger_entry_by_account ON ledger.ledger_entry (account_id);
CREATE INDEX ledger_entry_by_journal ON ledger.ledger_entry (journal_id);

-- Journal et écritures en ajout seul.
CREATE FUNCTION ledger.forbid_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'Table %.% en ajout seul : % interdit', TG_TABLE_SCHEMA, TG_TABLE_NAME, TG_OP
    USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE TRIGGER journal_append_only
  BEFORE UPDATE OR DELETE ON ledger.journal
  FOR EACH ROW EXECUTE FUNCTION ledger.forbid_mutation();
CREATE TRIGGER journal_no_truncate
  BEFORE TRUNCATE ON ledger.journal
  FOR EACH STATEMENT EXECUTE FUNCTION ledger.forbid_mutation();
CREATE TRIGGER ledger_entry_append_only
  BEFORE UPDATE OR DELETE ON ledger.ledger_entry
  FOR EACH ROW EXECUTE FUNCTION ledger.forbid_mutation();
CREATE TRIGGER ledger_entry_no_truncate
  BEFORE TRUNCATE ON ledger.ledger_entry
  FOR EACH STATEMENT EXECUTE FUNCTION ledger.forbid_mutation();

-- Un hold ne change que de statut, une seule fois, depuis ACTIVE ; il n'est jamais supprimé.
CREATE FUNCTION ledger.guard_hold_update() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    RAISE EXCEPTION 'Suppression de hold interdite (hold %)', OLD.id
      USING ERRCODE = 'integrity_constraint_violation';
  END IF;
  IF OLD.status <> 'ACTIVE' OR NEW.status = 'ACTIVE'
     OR NEW.transfer_id <> OLD.transfer_id
     OR NEW.account_id <> OLD.account_id
     OR NEW.amount_xof <> OLD.amount_xof THEN
    RAISE EXCEPTION 'Modification de hold interdite : % -> % (hold %)', OLD.status, NEW.status, OLD.id
      USING ERRCODE = 'integrity_constraint_violation';
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER hold_guard
  BEFORE UPDATE OR DELETE ON ledger.hold
  FOR EACH ROW EXECUTE FUNCTION ledger.guard_hold_update();

-- Chaque journal est équilibré et compte au moins deux lignes, vérifié au commit.
CREATE FUNCTION ledger.check_journal_balanced(checked_journal uuid) RETURNS void
LANGUAGE plpgsql AS $$
DECLARE
  total_debit  bigint;
  total_credit bigint;
  line_count   integer;
BEGIN
  SELECT coalesce(sum(debit_xof), 0), coalesce(sum(credit_xof), 0), count(*)
    INTO total_debit, total_credit, line_count
    FROM ledger.ledger_entry
   WHERE journal_id = checked_journal;
  IF line_count < 2 OR total_debit <> total_credit THEN
    RAISE EXCEPTION 'Journal % déséquilibré : % lignes, débits %, crédits %',
      checked_journal, line_count, total_debit, total_credit
      USING ERRCODE = 'check_violation';
  END IF;
END;
$$;

CREATE FUNCTION ledger.assert_new_journal_balanced() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  PERFORM ledger.check_journal_balanced(NEW.id);
  RETURN NULL;
END;
$$;

CREATE FUNCTION ledger.assert_entry_journal_balanced() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  PERFORM ledger.check_journal_balanced(NEW.journal_id);
  RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER journal_balanced
  AFTER INSERT ON ledger.journal
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION ledger.assert_new_journal_balanced();
CREATE CONSTRAINT TRIGGER ledger_entry_balanced
  AFTER INSERT ON ledger.ledger_entry
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION ledger.assert_entry_journal_balanced();

-- Solde disponible d'un compte client = Σ crédits − Σ débits − Σ holds actifs, jamais négatif.
-- Filet de sécurité : la garantie principale reste le verrou du compte pris par le service.
CREATE FUNCTION ledger.assert_available_non_negative() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
  account_type varchar(16);
  available    bigint;
BEGIN
  SELECT type INTO account_type FROM ledger.account WHERE id = NEW.account_id;
  IF account_type <> 'CUSTOMER' THEN
    RETURN NULL;
  END IF;
  SELECT coalesce((SELECT sum(credit_xof - debit_xof) FROM ledger.ledger_entry WHERE account_id = NEW.account_id), 0)
       - coalesce((SELECT sum(amount_xof) FROM ledger.hold WHERE account_id = NEW.account_id AND status = 'ACTIVE'), 0)
    INTO available;
  IF available < 0 THEN
    RAISE EXCEPTION 'Solde disponible négatif sur le compte % : % XOF', NEW.account_id, available
      USING ERRCODE = 'check_violation';
  END IF;
  RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER hold_keeps_available_non_negative
  AFTER INSERT OR UPDATE ON ledger.hold
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION ledger.assert_available_non_negative();
CREATE CONSTRAINT TRIGGER ledger_entry_keeps_available_non_negative
  AFTER INSERT ON ledger.ledger_entry
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION ledger.assert_available_non_negative();
