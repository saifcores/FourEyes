CREATE SCHEMA IF NOT EXISTS transfer;

CREATE TABLE transfer.beneficiary (
  id            varchar(32)  PRIMARY KEY,
  owner_id      varchar(64)  NOT NULL,
  name          varchar(140) NOT NULL,
  destination   varchar(64)  NOT NULL,
  channel       varchar(16)  NOT NULL CHECK (channel IN ('INTERNAL', 'INTERBANK', 'MOBILE_MONEY')),
  registered_at timestamptz  NOT NULL
);

CREATE INDEX beneficiary_by_owner ON transfer.beneficiary (owner_id);

CREATE TABLE transfer.transfer (
  id                        uuid PRIMARY KEY,
  idempotency_key           varchar(100) NOT NULL,
  request_fingerprint       varchar(64)  NOT NULL,
  maker_id                  varchar(64)  NOT NULL,
  debtor_account            varchar(32)  NOT NULL,
  beneficiary_id            varchar(32)  NOT NULL REFERENCES transfer.beneficiary (id),
  beneficiary_name          varchar(140) NOT NULL,
  beneficiary_destination   varchar(64)  NOT NULL,
  beneficiary_registered_at timestamptz  NOT NULL,
  amount_xof                bigint       NOT NULL CHECK (amount_xof > 0),
  channel                   varchar(16)  NOT NULL CHECK (channel IN ('INTERNAL', 'INTERBANK', 'MOBILE_MONEY')),
  status                    varchar(20)  NOT NULL CHECK (status IN (
                              'DRAFT', 'SUBMITTED', 'PENDING_APPROVAL', 'APPROVED', 'PROCESSING',
                              'SETTLED', 'FAILED', 'UNKNOWN', 'REJECTED', 'CANCELLED')),
  funds_reserved            boolean      NOT NULL,
  approval_granted          boolean      NOT NULL,
  rejection_reason          varchar(32),
  created_at                timestamptz  NOT NULL,
  updated_at                timestamptz  NOT NULL,
  version                   bigint       NOT NULL,
  CONSTRAINT transfer_idempotency_key_unique UNIQUE (idempotency_key),
  CONSTRAINT transfer_rejected_has_reason CHECK ((status = 'REJECTED') = (rejection_reason IS NOT NULL))
);

CREATE INDEX transfer_by_maker ON transfer.transfer (maker_id, created_at DESC);
CREATE INDEX transfer_by_status ON transfer.transfer (status, created_at DESC);

-- Piste d'audit, en ajout seul. Pas de clé étrangère : une tentative refusée est journalisée dans une
-- transaction séparée pendant que le virement est verrouillé.
CREATE TABLE transfer.transition_log (
  id          uuid PRIMARY KEY,
  transfer_id uuid        NOT NULL,
  from_status varchar(20),
  to_status   varchar(20) NOT NULL,
  actor       varchar(64) NOT NULL,
  reason      varchar(64),
  accepted    boolean     NOT NULL,
  at          timestamptz NOT NULL
);

CREATE INDEX transition_log_by_transfer ON transfer.transition_log (transfer_id, at);
CREATE INDEX transition_log_refused ON transfer.transition_log (at) WHERE NOT accepted;

CREATE FUNCTION transfer.forbid_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'Table %.% en ajout seul : % interdit', TG_TABLE_SCHEMA, TG_TABLE_NAME, TG_OP
    USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE TRIGGER transition_log_append_only
  BEFORE UPDATE OR DELETE ON transfer.transition_log
  FOR EACH ROW EXECUTE FUNCTION transfer.forbid_mutation();

-- Les données d'un virement sont figées dès la soumission (ADR-0004).
CREATE FUNCTION transfer.freeze_submitted_data() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  IF (NEW.debtor_account, NEW.beneficiary_id, NEW.amount_xof, NEW.channel, NEW.maker_id)
     IS DISTINCT FROM (OLD.debtor_account, OLD.beneficiary_id, OLD.amount_xof, OLD.channel, OLD.maker_id) THEN
    RAISE EXCEPTION 'Les données du virement % sont immuables', OLD.id
      USING ERRCODE = 'integrity_constraint_violation';
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER transfer_frozen_data
  BEFORE UPDATE ON transfer.transfer
  FOR EACH ROW EXECUTE FUNCTION transfer.freeze_submitted_data();
