package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.IndustryJobEntry;
import com.evefarm.model.IndustryJobRow;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Set;

public final class IndustryJobDao {

    private final Database database;

    public IndustryJobDao(Database database) {
        this.database = database;
    }

    public void saveForCharacter(long characterId, List<IndustryJobEntry> entries) {
        String insertSql = """
                INSERT INTO industry_job(
                  character_id, job_id, activity_id, status, blueprint_type_id, product_type_id,
                  runs, cost, facility_id, output_location_id, start_date, end_date)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(character_id, job_id) DO UPDATE SET
                  activity_id = excluded.activity_id, status = excluded.status,
                  blueprint_type_id = excluded.blueprint_type_id, product_type_id = excluded.product_type_id,
                  runs = excluded.runs, cost = excluded.cost, facility_id = excluded.facility_id,
                  output_location_id = excluded.output_location_id, start_date = excluded.start_date,
                  end_date = excluded.end_date
                """;
        database.transaction("Failed to save industry jobs for character " + characterId, connection -> {
            forgetOpen(connection, "industry_job", "character_id", characterId);
            Queries.saveAll(connection, insertSql, entries, (ps, entry) -> bind(ps, characterId, entry));
        });
    }

    static void forgetOpen(Connection connection, String table, String owner, long ownerId) throws SQLException {
        Queries.save(connection, "DELETE FROM " + table + " WHERE " + owner + " = ? "
                        + "AND (status IS NULL OR status NOT IN ('delivered', 'cancelled', 'reverted'))",
                ps -> ps.setLong(1, ownerId));
    }

    static void bind(PreparedStatement ps, long ownerId, IndustryJobEntry entry) throws SQLException {
        ps.setLong(1, ownerId);
        ps.setLong(2, entry.jobId());
        ps.setInt(3, entry.activityId());
        ps.setString(4, entry.status());
        ps.setInt(5, entry.blueprintTypeId());
        JdbcUtil.setNullable(ps, 6, entry.productTypeId());
        JdbcUtil.setNullable(ps, 7, entry.runs());
        JdbcUtil.setNullable(ps, 8, entry.cost());
        JdbcUtil.setNullable(ps, 9, entry.facilityId());
        JdbcUtil.setNullable(ps, 10, entry.outputLocationId());
        ps.setString(11, entry.startDate());
        ps.setString(12, entry.endDate());
    }

    public record FinishedJob(Instant endDate, int activityId, int blueprintTypeId, Integer productTypeId,
                              int runs) {
    }

    public List<FinishedJob> findFinished(Set<Long> characterIds, Instant since, Instant until) {
        if (characterIds.isEmpty()) {
            return List.of();
        }
        String sql = "SELECT end_date, activity_id, blueprint_type_id, product_type_id, runs "
                + "FROM industry_job WHERE character_id IN (" + JdbcUtil.placeholders(characterIds.size()) + ") "
                + "AND end_date >= ? AND end_date <= ? "
                + "AND (status IS NULL OR status NOT IN ('cancelled', 'reverted'))";
        return Queries.list(database, sql, "the finished industry jobs", ps -> {
            int index = JdbcUtil.setAll(ps, 1, characterIds);
            ps.setString(index++, since.toString());
            ps.setString(index, until.toString());
        }, IndustryJobDao::finished);
    }

    static FinishedJob finished(ResultSet rs) throws SQLException {
        Integer runs = JdbcUtil.getNullableInt(rs, "runs");
        String end = rs.getString("end_date");
        return new FinishedJob(end == null ? null : Instant.parse(end), rs.getInt("activity_id"),
                rs.getInt("blueprint_type_id"), JdbcUtil.getNullableInt(rs, "product_type_id"),
                runs == null ? 1 : runs);
    }

    public List<IndustryJobRow> listRows(Set<Long> characterIdFilter) {
        StringBuilder sql = new StringBuilder("""
                SELECT j.character_id, c.character_name, j.job_id, j.activity_id, j.status,
                       j.blueprint_type_id, j.product_type_id,
                       COALESCE(bp.name, 'Type #' || j.blueprint_type_id) AS blueprint_name,
                       CASE WHEN j.product_type_id IS NULL THEN NULL
                            ELSE COALESCE(pr.name, 'Type #' || j.product_type_id) END AS product_name,
                       j.runs, j.cost,
                       CASE WHEN j.facility_id IS NULL THEN NULL
                            ELSE COALESCE(l.name, 'Location #' || j.facility_id) END AS facility_name,
                       j.start_date, j.end_date
                FROM industry_job j
                JOIN characters c ON c.character_id = j.character_id
                LEFT JOIN type_cache bp ON bp.type_id = j.blueprint_type_id
                LEFT JOIN type_cache pr ON pr.type_id = j.product_type_id
                LEFT JOIN location_cache l ON l.location_id = j.facility_id
                WHERE c.removed_at IS NULL
                """);
        if (characterIdFilter != null && !characterIdFilter.isEmpty()) {
            String placeholders = JdbcUtil.placeholders(characterIdFilter.size());
            sql.append(" AND j.character_id IN (").append(placeholders).append(")");
        }
        sql.append(" ORDER BY j.end_date DESC");

        return Queries.list(database, sql.toString(), "the industry jobs", ps -> {
            if (characterIdFilter != null) {
                JdbcUtil.setAll(ps, 1, characterIdFilter);
            }
        }, rs -> row(rs, Owner.character(rs)));
    }

    static IndustryJobRow row(ResultSet rs, Owner owner) throws SQLException {
        return new IndustryJobRow(owner.id(), owner.name(), rs.getLong("job_id"), rs.getInt("activity_id"),
                rs.getString("status"), rs.getInt("blueprint_type_id"), rs.getString("blueprint_name"),
                JdbcUtil.getNullableInt(rs, "product_type_id"), rs.getString("product_name"),
                JdbcUtil.getNullableInt(rs, "runs"), JdbcUtil.getNullableDouble(rs, "cost"),
                rs.getString("facility_name"), rs.getString("start_date"), rs.getString("end_date"),
                owner.corporation());
    }
}
