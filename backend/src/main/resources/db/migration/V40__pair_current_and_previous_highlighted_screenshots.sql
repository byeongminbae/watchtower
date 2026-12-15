ALTER TABLE tower_snapshot RENAME COLUMN highlighted_screenshot_object_name TO current_highlighted_screenshot_object_name;
ALTER TABLE tower_snapshot
    ADD COLUMN previous_highlighted_screenshot_object_name character varying(255),
    ADD COLUMN highlightable_areas_object_name character varying(255);

ALTER TABLE notification RENAME COLUMN screenshot_object_name TO current_highlighted_screenshot_object_name;
ALTER TABLE notification
    ADD COLUMN previous_highlighted_screenshot_object_name character varying(255);
