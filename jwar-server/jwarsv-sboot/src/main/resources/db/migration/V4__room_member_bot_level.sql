-- jWar V4: how well each bot of a room plays (EASY, MEDIUM, HARD). Null for people.

ALTER TABLE room_members ADD COLUMN bot_level VARCHAR(10);
