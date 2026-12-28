CREATE TABLE planet_colony (
  character_id     INTEGER NOT NULL REFERENCES characters(character_id) ON DELETE CASCADE,
  planet_id        INTEGER NOT NULL,
  solar_system_id  INTEGER NOT NULL,
  planet_type      TEXT NOT NULL,
  planet_name      TEXT,
  upgrade_level    INTEGER NOT NULL,
  last_update      TEXT NOT NULL,
  layout_json      TEXT NOT NULL,
  updated_at       TEXT NOT NULL,
  PRIMARY KEY (character_id, planet_id)
);

CREATE TABLE sde_planet_schematic (
  schematic_id     INTEGER PRIMARY KEY,
  name             TEXT NOT NULL,
  cycle_seconds    INTEGER NOT NULL,
  output_type_id   INTEGER NOT NULL,
  output_quantity  INTEGER NOT NULL
);

CREATE TABLE sde_planet_schematic_input (
  schematic_id  INTEGER NOT NULL,
  type_id       INTEGER NOT NULL,
  quantity      INTEGER NOT NULL,
  PRIMARY KEY (schematic_id, type_id)
) WITHOUT ROWID;

CREATE TABLE sde_planet_item (
  type_id   INTEGER PRIMARY KEY,
  name      TEXT NOT NULL,
  group_id  INTEGER NOT NULL,
  volume    REAL NOT NULL,
  capacity  REAL NOT NULL
);
