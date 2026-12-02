-- Ordre d'insertion de la piste d'audit : plusieurs transitions appliquées dans une même réaction
-- partagent le même horodatage.
ALTER TABLE transfer.transition_log ADD COLUMN seq bigint GENERATED ALWAYS AS IDENTITY;

DROP INDEX transfer.transition_log_by_transfer;
CREATE INDEX transition_log_by_transfer ON transfer.transition_log (transfer_id, seq);
