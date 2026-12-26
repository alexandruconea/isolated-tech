ALTER TABLE sde_ore ADD COLUMN name TEXT;
ALTER TABLE sde_ore ADD COLUMN group_id INTEGER;
ALTER TABLE sde_ore ADD COLUMN family TEXT;
ALTER TABLE sde_ore ADD COLUMN volume REAL;
ALTER TABLE sde_ore ADD COLUMN on_market INTEGER;
ALTER TABLE sde_ore ADD COLUMN compressed_volume REAL;
ALTER TABLE sde_ore ADD COLUMN batch_type_id INTEGER;
ALTER TABLE sde_ore ADD COLUMN batch_volume REAL;

CREATE TABLE sde_refined_material (
  type_id   INTEGER PRIMARY KEY,
  name      TEXT NOT NULL,
  volume    REAL NOT NULL,
  group_id  INTEGER NOT NULL
);
