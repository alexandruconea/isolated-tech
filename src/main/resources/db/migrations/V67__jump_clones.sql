CREATE TABLE character_clones (
  character_id          INTEGER PRIMARY KEY REFERENCES characters(character_id) ON DELETE CASCADE,
  home_location_id      INTEGER,
  last_clone_jump_date  TEXT,
  updated_at            TEXT NOT NULL
);

-- jump_clone_id 0 is the clone the character is in; EVE gives the jump clones positive ids
CREATE TABLE character_clone (
  character_id   INTEGER NOT NULL REFERENCES characters(character_id) ON DELETE CASCADE,
  jump_clone_id  INTEGER NOT NULL,
  location_id    INTEGER,
  name           TEXT,
  implants       TEXT NOT NULL,
  PRIMARY KEY (character_id, jump_clone_id)
);

CREATE TABLE implant_slot (
  type_id  INTEGER PRIMARY KEY,
  slot     INTEGER NOT NULL
);
