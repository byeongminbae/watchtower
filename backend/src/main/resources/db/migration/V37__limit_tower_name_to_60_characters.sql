UPDATE tower
SET name = left(name, 60)
WHERE char_length(name) > 60;

ALTER TABLE tower ALTER COLUMN name TYPE varchar(60);
