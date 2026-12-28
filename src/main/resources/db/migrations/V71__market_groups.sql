-- the groups of EVE's market and what is sold in them; a group without a parent is at the top
CREATE TABLE sde_market_group (
  group_id   INTEGER PRIMARY KEY,
  parent_id  INTEGER,
  name       TEXT NOT NULL
);

CREATE TABLE sde_market_item (
  type_id   INTEGER PRIMARY KEY,
  group_id  INTEGER NOT NULL,
  name      TEXT NOT NULL,
  volume    REAL NOT NULL
);
