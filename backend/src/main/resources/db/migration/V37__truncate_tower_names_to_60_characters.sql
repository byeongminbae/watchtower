UPDATE tower
SET name = left(name, 60)
WHERE char_length(name) > 60;
