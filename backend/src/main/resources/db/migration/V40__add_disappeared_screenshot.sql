ALTER TABLE tower_snapshot
    ADD COLUMN highlightable_areas_object_name character varying(255),
    ADD COLUMN disappeared_screenshot_object_name character varying(255);

ALTER TABLE notification
    ADD COLUMN disappeared_screenshot_object_name character varying(255);
