ALTER TABLE tower_request_history
    DROP CONSTRAINT tower_request_history_crawler_result_code_check,
    ADD CONSTRAINT tower_request_history_crawler_result_code_check
        CHECK (crawler_result_code IN ('FETCHED', 'URL_NOT_ALLOWED', 'NAVIGATION_TIMEOUT', 'PROCESSING_TIMEOUT', 'TEXT_TOO_LARGE', 'NAVIGATION_FAILED', 'INVALID_SELECTOR', 'UNKNOWN'));

ALTER TABLE tower
    DROP CONSTRAINT tower_last_crawler_result_code_check,
    ADD CONSTRAINT tower_last_crawler_result_code_check
        CHECK (last_crawler_result_code IN ('FETCHED', 'URL_NOT_ALLOWED', 'NAVIGATION_TIMEOUT', 'PROCESSING_TIMEOUT', 'TEXT_TOO_LARGE', 'NAVIGATION_FAILED', 'INVALID_SELECTOR', 'UNKNOWN'));
