-- the UNIQUE keys of these three tables begin with the same columns
DROP INDEX IF EXISTS idx_asset_current_character;
DROP INDEX IF EXISTS idx_tracker_snapshot_char_time;
DROP INDEX IF EXISTS idx_character_kills_char_time;

DROP INDEX IF EXISTS idx_lp_purchase_type;
DROP INDEX IF EXISTS idx_sde_npc_type_name;

DROP INDEX IF EXISTS idx_sde_item_type_name;
CREATE INDEX idx_sde_item_type_name ON sde_item_type(type_name COLLATE NOCASE);

-- SQLite uses these only for reads that repeat their condition word for word
CREATE INDEX idx_wallet_transaction_sales ON wallet_transaction(date, type_id, quantity)
WHERE is_buy = 0;
CREATE INDEX idx_wallet_journal_lp_store ON wallet_journal_entry(date)
WHERE ref_type = 'lp_store';
CREATE INDEX idx_wallet_journal_mission_agent ON wallet_journal_entry(first_party_id)
WHERE ref_type IN ('agent_mission_reward', 'agent_mission_time_bonus_reward');
