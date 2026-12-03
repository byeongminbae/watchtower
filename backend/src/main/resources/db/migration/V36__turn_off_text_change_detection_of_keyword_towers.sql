UPDATE tower
SET detect_text_change = false
WHERE detect_text_change
  AND EXISTS (SELECT 1
              FROM detection_condition c
              WHERE c.tower_id = tower.id
                AND c.dtype = 'KEYWORD'
                AND c.deleted_at IS NULL);
