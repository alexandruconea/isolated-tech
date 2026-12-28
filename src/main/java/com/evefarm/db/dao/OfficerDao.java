package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.model.ItemType;
import com.evefarm.model.JournalPayout;
import com.evefarm.model.OfficerDrop;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class OfficerDao {

    private final Database database;

    public OfficerDao(Database database) {
        this.database = database;
    }

    public void saveDetails(long characterId, String officerName, Instant firstSeenAt, String belt, String notes) {
        String sql = """
                INSERT INTO officer_sighting(character_id, officer_name, first_seen_at, belt, notes)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT(character_id, officer_name, first_seen_at) DO UPDATE SET
                  belt = excluded.belt,
                  notes = excluded.notes
                """;
        Queries.save(database, sql, "Failed to save details for " + officerName, ps -> {
            ps.setLong(1, characterId);
            ps.setString(2, officerName);
            ps.setString(3, firstSeenAt.toString());
            ps.setString(4, belt);
            ps.setString(5, notes);
        });
    }

    public void savePayout(long characterId, String officerName, Instant firstSeenAt, JournalPayout payout) {
        String sql = """
                INSERT INTO officer_sighting(character_id, officer_name, first_seen_at, payout_at, payout_amount,
                  payout_reason, payout_description)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(character_id, officer_name, first_seen_at) DO UPDATE SET
                  payout_at = excluded.payout_at,
                  payout_amount = excluded.payout_amount,
                  payout_reason = excluded.payout_reason,
                  payout_description = excluded.payout_description
                """;
        Queries.save(database, sql, "Failed to save the bounty payout for " + officerName, ps -> {
            ps.setLong(1, characterId);
            ps.setString(2, officerName);
            ps.setString(3, firstSeenAt.toString());
            ps.setString(4, payout.paidAt().toString());
            ps.setDouble(5, payout.amount());
            ps.setString(6, payout.reason());
            ps.setString(7, payout.description());
        });
    }

    public void addDrop(long characterId, String officerName, Instant firstSeenAt, ItemType item, int quantity,
                        double unitPrice) {
        String sql = """
                INSERT INTO officer_drop(character_id, officer_name, first_seen_at, type_id, type_name, quantity,
                  unit_price, added_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        Queries.save(database, sql, "Failed to add a drop for " + officerName, ps -> {
            ps.setLong(1, characterId);
            ps.setString(2, officerName);
            ps.setString(3, firstSeenAt.toString());
            ps.setInt(4, item.typeId());
            ps.setString(5, item.typeName());
            ps.setInt(6, quantity);
            ps.setDouble(7, unitPrice);
            ps.setString(8, Instant.now().toString());
        });
    }

    public void removeDrop(long dropId) {
        Queries.save(database, "DELETE FROM officer_drop WHERE id = ?", "Failed to remove drop " + dropId,
                ps -> ps.setLong(1, dropId));
    }

    public List<OfficerDrop> listDrops(long characterId, String officerName, Instant firstSeenAt) {
        String sql = """
                SELECT id, type_id, type_name, quantity, unit_price FROM officer_drop
                WHERE character_id = ? AND officer_name = ? AND first_seen_at = ?
                ORDER BY quantity * unit_price DESC, type_name
                """;
        return Queries.list(database, sql, "the drops of " + officerName, ps -> {
            ps.setLong(1, characterId);
            ps.setString(2, officerName);
            ps.setString(3, firstSeenAt.toString());
        }, rs -> new OfficerDrop(rs.getLong("id"), rs.getInt("type_id"), rs.getString("type_name"),
                rs.getInt("quantity"), rs.getDouble("unit_price")));
    }

    public List<String> listBelts(String solarSystem) {
        String sql = """
                SELECT belt_name FROM asteroid_belt_cache WHERE solar_system = ?
                ORDER BY MIN(belt_id) OVER (PARTITION BY substr(belt_name, 1, instr(belt_name, ' - '))),
                         length(belt_name), belt_name
                """;
        return Queries.list(database, sql, "the belts of " + solarSystem, ps -> ps.setString(1, solarSystem),
                rs -> rs.getString("belt_name"));
    }

    public void saveBelts(String solarSystem, Map<Long, String> beltNamesById) {
        String sql = """
                INSERT INTO asteroid_belt_cache(solar_system, belt_id, belt_name) VALUES (?, ?, ?)
                ON CONFLICT(solar_system, belt_id) DO UPDATE SET belt_name = excluded.belt_name
                """;
        database.transaction("Failed to save belts for " + solarSystem, connection ->
                Queries.saveAll(connection, sql, beltNamesById.entrySet(), (ps, belt) -> {
                    ps.setString(1, solarSystem);
                    ps.setLong(2, belt.getKey());
                    ps.setString(3, belt.getValue());
                }));
    }
}
