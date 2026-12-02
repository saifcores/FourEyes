-- Spring Modulith marque une publication terminée par (serialized_event, listener_id) et non par id :
-- sans index, chaque fin de listener parcourt toute la table, qui grossit avec chaque événement.
CREATE INDEX event_publication_by_event
  ON event_publication USING hash (serialized_event);
