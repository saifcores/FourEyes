CREATE SCHEMA IF NOT EXISTS approval;

CREATE TABLE approval.approval_request (
  id             uuid PRIMARY KEY,
  transfer_id    uuid        NOT NULL UNIQUE,
  maker_id       varchar(64) NOT NULL,
  amount_xof     bigint      NOT NULL CHECK (amount_xof > 0),
  required_level varchar(8)  NOT NULL CHECK (required_level IN ('AUTO', 'N1', 'N2')),
  created_at     timestamptz NOT NULL,
  expires_at     timestamptz NOT NULL,
  status         varchar(16) NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'EXPIRED', 'CLOSED')),
  decided_at     timestamptz,
  version        bigint      NOT NULL
);

CREATE INDEX approval_request_pending ON approval.approval_request (expires_at) WHERE status = 'PENDING';

-- Quatre yeux garantis en base (ADR-0005) : le validateur n'est jamais l'initiateur,
-- une seule décision par validateur et par niveau.
CREATE TABLE approval.approval (
  id                  uuid PRIMARY KEY,
  approval_request_id uuid        NOT NULL REFERENCES approval.approval_request (id),
  maker_id            varchar(64) NOT NULL,
  approver_id         varchar(64) NOT NULL,
  level               varchar(8)  NOT NULL CHECK (level IN ('N1', 'N2')),
  decision            varchar(16) NOT NULL CHECK (decision IN ('APPROVED', 'REJECTED')),
  comment             varchar(500),
  decided_at          timestamptz NOT NULL,
  CONSTRAINT approval_one_decision_per_approver UNIQUE (approval_request_id, approver_id),
  CONSTRAINT approval_one_decision_per_level UNIQUE (approval_request_id, level),
  CONSTRAINT approval_four_eyes CHECK (approver_id <> maker_id)
);

-- Le maker recopié doit être celui de la demande.
CREATE FUNCTION approval.check_copied_maker() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM approval.approval_request r
                  WHERE r.id = NEW.approval_request_id AND r.maker_id = NEW.maker_id) THEN
    RAISE EXCEPTION 'maker_id % ne correspond pas à la demande %', NEW.maker_id, NEW.approval_request_id
      USING ERRCODE = 'integrity_constraint_violation';
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER approval_maker_matches_request
  BEFORE INSERT ON approval.approval
  FOR EACH ROW EXECUTE FUNCTION approval.check_copied_maker();

CREATE TABLE approval.refused_attempt (
  id          uuid PRIMARY KEY,
  transfer_id uuid        NOT NULL,
  actor       varchar(64) NOT NULL,
  reason      varchar(32) NOT NULL,
  at          timestamptz NOT NULL
);

CREATE INDEX refused_attempt_by_transfer ON approval.refused_attempt (transfer_id);
