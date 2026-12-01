-- Registre de publication des événements de Spring Modulith (outbox), entité JpaEventPublication 2.2.
CREATE TABLE event_publication (
  id                     uuid PRIMARY KEY,
  listener_id            text        NOT NULL,
  event_type             text        NOT NULL,
  serialized_event       text        NOT NULL,
  publication_date       timestamptz NOT NULL,
  completion_date        timestamptz,
  status                 varchar(16),
  completion_attempts    integer     NOT NULL DEFAULT 0,
  last_resubmission_date timestamptz
);

CREATE INDEX event_publication_incomplete
  ON event_publication (publication_date)
  WHERE completion_date IS NULL;
