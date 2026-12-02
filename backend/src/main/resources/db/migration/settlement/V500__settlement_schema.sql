CREATE SCHEMA IF NOT EXISTS settlement;

-- Un seul ordre par virement : l'unicité de transfer_id interdit tout renvoi au rail (ADR-0006).
CREATE TABLE settlement.payment_order (
  id                         uuid PRIMARY KEY,
  transfer_id                uuid         NOT NULL UNIQUE,
  debtor_account             varchar(32)  NOT NULL,
  beneficiary_name           varchar(140) NOT NULL,
  destination                varchar(64)  NOT NULL,
  amount_xof                 bigint       NOT NULL CHECK (amount_xof > 0),
  channel                    varchar(16)  NOT NULL CHECK (channel IN ('INTERNAL', 'INTERBANK', 'MOBILE_MONEY')),
  sent_at                    timestamptz  NOT NULL,
  status                     varchar(16)  NOT NULL CHECK (status IN ('SENT', 'UNKNOWN', 'SETTLED', 'FAILED')),
  failure_reason             varchar(64),
  resolved_by_reconciliation boolean      NOT NULL,
  resolved_at                timestamptz,
  version                    bigint       NOT NULL,
  CONSTRAINT payment_order_failed_has_reason CHECK ((status = 'FAILED') = (failure_reason IS NOT NULL)),
  CONSTRAINT payment_order_final_is_resolved CHECK ((status IN ('SETTLED', 'FAILED')) = (resolved_at IS NOT NULL))
);

CREATE INDEX payment_order_awaiting ON settlement.payment_order (sent_at) WHERE status IN ('SENT', 'UNKNOWN');

-- Transitions autorisées : SENT -> UNKNOWN | SETTLED | FAILED, UNKNOWN -> SETTLED | FAILED.
-- Un résultat définitif n'est jamais modifié.
CREATE FUNCTION settlement.guard_order_status() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  IF OLD.status = NEW.status THEN
    IF OLD.status IN ('SETTLED', 'FAILED') AND ROW(OLD.*) IS DISTINCT FROM ROW(NEW.*) THEN
      RAISE EXCEPTION 'Ordre % définitif : modification interdite', OLD.id
        USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
  END IF;
  IF (OLD.status = 'SENT' AND NEW.status IN ('UNKNOWN', 'SETTLED', 'FAILED'))
     OR (OLD.status = 'UNKNOWN' AND NEW.status IN ('SETTLED', 'FAILED')) THEN
    RETURN NEW;
  END IF;
  RAISE EXCEPTION 'Transition d''ordre interdite : % -> %', OLD.status, NEW.status
    USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE TRIGGER payment_order_status_guard
  BEFORE UPDATE ON settlement.payment_order
  FOR EACH ROW EXECUTE FUNCTION settlement.guard_order_status();

CREATE FUNCTION settlement.forbid_delete() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'Suppression interdite sur %', TG_TABLE_NAME
    USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE TRIGGER payment_order_no_delete
  BEFORE DELETE ON settlement.payment_order
  FOR EACH ROW EXECUTE FUNCTION settlement.forbid_delete();
