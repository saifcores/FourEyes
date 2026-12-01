CREATE SCHEMA IF NOT EXISTS screening;

CREATE TABLE screening.account_profile (
  account_number varchar(32) PRIMARY KEY,
  owner_id       varchar(64) NOT NULL,
  kyc_level      varchar(16) NOT NULL CHECK (kyc_level IN ('LEVEL_1', 'LEVEL_2'))
);

CREATE TABLE screening.sanctions_entry (
  id        serial PRIMARY KEY,
  name      varchar(140) NOT NULL,
  list_name varchar(64)  NOT NULL
);

CREATE TABLE screening.daily_usage (
  account_number varchar(32) NOT NULL,
  business_date  date        NOT NULL,
  consumed_xof   bigint      NOT NULL CHECK (consumed_xof >= 0),
  PRIMARY KEY (account_number, business_date)
);

CREATE TABLE screening.screening_case (
  transfer_id        uuid PRIMARY KEY,
  maker_id           varchar(64)  NOT NULL,
  debtor_account     varchar(32)  NOT NULL,
  amount_xof         bigint       NOT NULL CHECK (amount_xof > 0),
  beneficiary_name   varchar(140) NOT NULL,
  new_beneficiary    boolean      NOT NULL,
  business_date      date         NOT NULL,
  consumed_limit_xof bigint       NOT NULL CHECK (consumed_limit_xof >= 0),
  created_at         timestamptz  NOT NULL,
  status             varchar(16)  NOT NULL CHECK (status IN ('PASSED', 'BLOCKED', 'IN_REVIEW', 'CLEARED', 'CONFIRMED')),
  rejection_reason   varchar(32),
  alert_details      varchar(500),
  limit_released     boolean      NOT NULL,
  reviewer_id        varchar(64),
  review_comment     varchar(500),
  decided_at         timestamptz,
  CONSTRAINT screening_case_reviewer_is_not_maker CHECK (reviewer_id IS NULL OR reviewer_id <> maker_id)
);

CREATE INDEX screening_case_in_review ON screening.screening_case (created_at) WHERE status = 'IN_REVIEW';
