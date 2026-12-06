ALTER TABLE tower_snapshot
    ADD COLUMN has_different_text boolean NOT NULL DEFAULT false,
    ADD COLUMN has_different_image boolean NOT NULL DEFAULT false;

UPDATE tower_snapshot AS current_snapshot
SET has_different_text = CASE
        WHEN tower.ignore_date_time
            THEN current_snapshot.date_time_ignored_text_hash <> previous_snapshot.date_time_ignored_text_hash
        ELSE current_snapshot.text_hash <> previous_snapshot.text_hash
    END,
    has_different_image = COALESCE(current_snapshot.image_hash <> previous_snapshot.image_hash, false)
FROM tower, tower_snapshot AS previous_snapshot
WHERE tower.id = current_snapshot.tower_id
  AND previous_snapshot.id = (
      SELECT id
      FROM tower_snapshot
      WHERE tower_id = current_snapshot.tower_id
        AND created_at < current_snapshot.created_at
      ORDER BY created_at DESC
      LIMIT 1
  );
