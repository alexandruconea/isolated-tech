package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.BlueprintEntry;
import com.evefarm.model.BlueprintRow;
import com.evefarm.model.IndustryJobEntry;
import com.evefarm.model.IndustryJobRow;

import java.time.Instant;
import java.util.List;
import java.util.Set;

public final class CorporationIndustryDao {

    public record Job(IndustryJobEntry entry, Long installerId) {
    }

    private final Database database;

    public CorporationIndustryDao(Database database) {
        this.database = database;
    }

    public void saveJobs(long corporationId, List<Job> jobs) {
        String insertSql = """
                INSERT INTO corporation_industry_job(
                  corporation_id, job_id, activity_id, status, blueprint_type_id, product_type_id,
                  runs, cost, facility_id, output_location_id, start_date, end_date, installer_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(corporation_id, job_id) DO UPDATE SET
                  activity_id = excluded.activity_id, status = excluded.status,
                  blueprint_type_id = excluded.blueprint_type_id, product_type_id = excluded.product_type_id,
                  runs = excluded.runs, cost = excluded.cost, facility_id = excluded.facility_id,
                  output_location_id = excluded.output_location_id, start_date = excluded.start_date,
                  end_date = excluded.end_date, installer_id = excluded.installer_id
                """;
        database.transaction("Failed to save the industry jobs of corporation " + corporationId, connection -> {
            IndustryJobDao.forgetOpen(connection, "corporation_industry_job", "corporation_id", corporationId);
            Queries.saveAll(connection, insertSql, jobs, (ps, job) -> {
                IndustryJobDao.bind(ps, corporationId, job.entry());
                JdbcUtil.setNullable(ps, 13, job.installerId());
            });
        });
    }

    public List<IndustryJobDao.FinishedJob> listOpenJobs(long corporationId) {
        return Queries.list(database, """
                SELECT end_date, activity_id, blueprint_type_id, product_type_id, runs
                FROM corporation_industry_job
                WHERE corporation_id = ? AND status IN ('active', 'paused', 'ready')
                """, "the open industry jobs of corporation " + corporationId,
                ps -> ps.setLong(1, corporationId), IndustryJobDao::finished);
    }

    public List<IndustryJobDao.FinishedJob> findFinished(Set<Long> corporationIds, Instant since, Instant until) {
        if (corporationIds.isEmpty()) {
            return List.of();
        }
        return Queries.list(database, "SELECT end_date, activity_id, blueprint_type_id, "
                        + "product_type_id, runs FROM corporation_industry_job WHERE corporation_id IN ("
                        + JdbcUtil.placeholders(corporationIds.size()) + ") AND end_date >= ? AND end_date <= ? "
                        + "AND (status IS NULL OR status NOT IN ('cancelled', 'reverted'))",
                "the finished industry jobs of the corporations", ps -> {
                    int index = JdbcUtil.setAll(ps, 1, corporationIds);
                    ps.setString(index++, since.toString());
                    ps.setString(index, until.toString());
                }, IndustryJobDao::finished);
    }

    public List<IndustryJobRow> listJobRows() {
        String sql = """
                SELECT j.corporation_id, co.name AS corporation_name, co.ticker, ins.name AS installer_name,
                       j.job_id, j.activity_id, j.status, j.blueprint_type_id, j.product_type_id,
                       COALESCE(bp.name, 'Type #' || j.blueprint_type_id) AS blueprint_name,
                       CASE WHEN j.product_type_id IS NULL THEN NULL
                            ELSE COALESCE(pr.name, 'Type #' || j.product_type_id) END AS product_name,
                       j.runs, j.cost,
                       CASE WHEN j.facility_id IS NULL THEN NULL
                            ELSE COALESCE(l.name, 'Location #' || j.facility_id) END AS facility_name,
                       j.start_date, j.end_date
                FROM corporation_industry_job j
                JOIN corporation co ON co.corporation_id = j.corporation_id
                LEFT JOIN entity_name_cache ins ON ins.entity_id = j.installer_id
                LEFT JOIN type_cache bp ON bp.type_id = j.blueprint_type_id
                LEFT JOIN type_cache pr ON pr.type_id = j.product_type_id
                LEFT JOIN location_cache l ON l.location_id = j.facility_id
                ORDER BY j.end_date DESC
                """;
        return Queries.list(database, sql, "the corporation industry jobs",
                rs -> IndustryJobDao.row(rs, Owner.corporation(rs).and(rs.getString("installer_name"))));
    }

    public void replaceBlueprints(long corporationId, List<BlueprintEntry> blueprints) {
        database.transaction("Failed to save the blueprints of corporation " + corporationId, connection ->
                BlueprintDao.replace(connection, "corporation_blueprint", "corporation_id", corporationId, blueprints));
    }

    public List<BlueprintRow> listBlueprintRows() {
        String sql = """
                SELECT b.corporation_id, co.name AS corporation_name, co.ticker, b.item_id, b.type_id,
                       COALESCE(t.name, 'Type #' || b.type_id) AS type_name, t.group_name, b.quantity,
                       b.material_efficiency, b.time_efficiency, b.runs,
                       COALESCE(al.name, l.name, CASE WHEN COALESCE(a.location_id, b.location_id) IS NULL
                                                      THEN 'Unknown'
                                                      ELSE 'Location #' || COALESCE(a.location_id, b.location_id)
                                                 END) AS location_name,
                       a.container_name,
                       CASE WHEN b.location_flag LIKE 'CorpSAG%'
                            THEN 'Hangar ' || substr(b.location_flag, 8) || COALESCE(': ' || d.name, '')
                            ELSE b.location_flag END AS location_flag
                FROM corporation_blueprint b
                JOIN corporation co ON co.corporation_id = b.corporation_id
                LEFT JOIN corporation_asset a ON a.corporation_id = b.corporation_id AND a.item_id = b.item_id
                LEFT JOIN location_cache al ON al.location_id = a.location_id
                LEFT JOIN location_cache l ON l.location_id = b.location_id
                LEFT JOIN type_cache t ON t.type_id = b.type_id
                LEFT JOIN corporation_division d ON d.corporation_id = b.corporation_id AND d.kind = 'hangar'
                     AND b.location_flag LIKE 'CorpSAG%' AND d.division = CAST(substr(b.location_flag, 8) AS INTEGER)
                ORDER BY type_name, b.material_efficiency DESC, b.time_efficiency DESC
                """;
        return Queries.list(database, sql, "the corporation blueprints",
                rs -> BlueprintDao.row(rs, Owner.corporation(rs)));
    }
}
