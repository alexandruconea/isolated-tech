-- a place is the station of a trade hub or a whole region; their ids never overlap
CREATE TABLE market_place_price (
  place_id         INTEGER NOT NULL,
  type_id          INTEGER NOT NULL,
  sell_min         REAL,
  sell_percentile  REAL,
  sell_median      REAL,
  sell_avg         REAL,
  buy_max          REAL,
  buy_percentile   REAL,
  buy_median       REAL,
  buy_avg          REAL,
  sell_volume      REAL NOT NULL,
  buy_volume       REAL NOT NULL,
  sell_orders      INTEGER NOT NULL,
  buy_orders       INTEGER NOT NULL,
  fetched_at       TEXT NOT NULL,
  PRIMARY KEY (place_id, type_id)
) WITHOUT ROWID;

-- day counts the days since 1970-01-01
CREATE TABLE market_daily_price (
  region_id  INTEGER NOT NULL,
  type_id    INTEGER NOT NULL,
  day        INTEGER NOT NULL,
  average    REAL NOT NULL,
  highest    REAL NOT NULL,
  lowest     REAL NOT NULL,
  volume     INTEGER NOT NULL,
  orders     INTEGER NOT NULL,
  PRIMARY KEY (region_id, type_id, day)
) WITHOUT ROWID;

CREATE TABLE market_daily_price_read (
  region_id   INTEGER NOT NULL,
  type_id     INTEGER NOT NULL,
  fetched_at  TEXT NOT NULL,
  PRIMARY KEY (region_id, type_id)
) WITHOUT ROWID;
