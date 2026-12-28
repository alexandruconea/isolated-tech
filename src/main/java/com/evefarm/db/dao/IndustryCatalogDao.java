package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.BlueprintChoice;
import com.evefarm.model.Decryptor;
import com.evefarm.model.IndustryActivity;
import com.evefarm.model.IndustryCatalog;
import com.evefarm.model.IndustryType;
import com.evefarm.model.InventionSource;
import com.evefarm.model.ItemKind;
import com.evefarm.model.SkillRequirement;
import com.evefarm.model.SolarSystem;
import com.evefarm.model.TypeQuantity;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class IndustryCatalogDao {

    private static final List<String> TABLES = List.of("sde_industry_type", "sde_industry_activity",
            "sde_industry_material", "sde_industry_product", "sde_industry_skill", "sde_decryptor",
            "sde_solar_system");

    private final Database database;

    public IndustryCatalogDao(Database database) {
        this.database = database;
    }

    public void replaceAll(IndustryCatalog catalog, List<Decryptor> decryptors, List<SolarSystem> solarSystems) {
        database.transaction("Failed to save the industry data", connection -> {
            try (Statement statement = connection.createStatement()) {
                for (String table : TABLES) {
                    statement.executeUpdate("DELETE FROM " + table);
                }
            }
            insertTypes(connection, catalog.types());
            insertActivities(connection, catalog.activities());
            insertDecryptors(connection, decryptors);
            insertSolarSystems(connection, solarSystems);
        });
    }

    private static void insertTypes(Connection connection, List<IndustryType> types) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO sde_industry_type(type_id, name, group_name, category_name, published, meta_group,
                                              group_id, category_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """)) {
            for (IndustryType type : types) {
                ps.setInt(1, type.typeId());
                ps.setString(2, type.name());
                ps.setString(3, type.groupName());
                ps.setString(4, type.categoryName());
                ps.setInt(5, type.published() ? 1 : 0);
                ps.setString(6, type.metaGroup());
                ps.setInt(7, type.groupId());
                ps.setInt(8, type.categoryId());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void insertActivities(Connection connection, List<IndustryActivity> activities)
            throws SQLException {
        try (PreparedStatement activity = connection.prepareStatement(
                "INSERT INTO sde_industry_activity(blueprint_id, activity_id, time) VALUES (?, ?, ?)");
             PreparedStatement material = connection.prepareStatement(
                     "INSERT OR REPLACE INTO sde_industry_material(blueprint_id, activity_id, material_id, quantity) "
                             + "VALUES (?, ?, ?, ?)");
             PreparedStatement product = connection.prepareStatement(
                     "INSERT OR REPLACE INTO sde_industry_product(blueprint_id, activity_id, product_id, quantity, "
                             + "probability) VALUES (?, ?, ?, ?, ?)");
             PreparedStatement skill = connection.prepareStatement(
                     "INSERT OR REPLACE INTO sde_industry_skill(blueprint_id, activity_id, skill_id, level) "
                             + "VALUES (?, ?, ?, ?)")) {
            for (IndustryActivity entry : activities) {
                activity.setInt(1, entry.blueprintId());
                activity.setInt(2, entry.activityId());
                activity.setLong(3, entry.timeSeconds());
                activity.addBatch();
                for (TypeQuantity input : entry.materials()) {
                    material.setInt(1, entry.blueprintId());
                    material.setInt(2, entry.activityId());
                    material.setInt(3, input.typeId());
                    material.setLong(4, input.quantity());
                    material.addBatch();
                }
                for (TypeQuantity output : entry.products()) {
                    product.setInt(1, entry.blueprintId());
                    product.setInt(2, entry.activityId());
                    product.setInt(3, output.typeId());
                    product.setLong(4, output.quantity());
                    JdbcUtil.setNullable(product, 5, entry.probabilities().get(output.typeId()));
                    product.addBatch();
                }
                for (SkillRequirement requirement : entry.skills()) {
                    skill.setInt(1, entry.blueprintId());
                    skill.setInt(2, entry.activityId());
                    skill.setInt(3, requirement.skillId());
                    skill.setInt(4, requirement.level());
                    skill.addBatch();
                }
            }
            activity.executeBatch();
            material.executeBatch();
            product.executeBatch();
            skill.executeBatch();
        }
    }

    private static void insertDecryptors(Connection connection, List<Decryptor> decryptors) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO sde_decryptor(type_id, name, probability_multiplier, me_modifier, te_modifier,
                                          runs_modifier)
                VALUES (?, ?, ?, ?, ?, ?)
                """)) {
            for (Decryptor decryptor : decryptors) {
                ps.setInt(1, decryptor.typeId());
                ps.setString(2, decryptor.name());
                ps.setDouble(3, decryptor.probabilityMultiplier());
                ps.setInt(4, decryptor.meModifier());
                ps.setInt(5, decryptor.teModifier());
                ps.setInt(6, decryptor.runsModifier());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void insertSolarSystems(Connection connection, List<SolarSystem> solarSystems)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO sde_solar_system(solar_system_id, name, security, region_name) VALUES (?, ?, ?, ?)")) {
            for (SolarSystem system : solarSystems) {
                ps.setLong(1, system.systemId());
                ps.setString(2, system.name());
                ps.setDouble(3, system.security());
                ps.setString(4, system.regionName());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    public int countActivities() {
        return Queries.count(database, "SELECT COUNT(*) FROM sde_industry_activity", "the industry data");
    }

    public int countSolarSystems() {
        return Queries.count(database, "SELECT COUNT(*) FROM sde_solar_system", "the solar systems");
    }

    public List<SolarSystem> solarSystems() {
        return Queries.list(database, """
                SELECT solar_system_id, name, security, region_name
                FROM sde_solar_system ORDER BY name COLLATE NOCASE
                """, "the solar systems",
                rs -> new SolarSystem(rs.getLong(1), rs.getString(2), rs.getDouble(3), rs.getString(4)));
    }

    public List<BlueprintChoice> manufacturingChoices() {
        String sql = """
                SELECT p.blueprint_id, t.name, t.group_name, t.category_name, t.meta_group
                FROM sde_industry_product p
                JOIN sde_industry_type t ON t.type_id = p.product_id
                JOIN sde_industry_type b ON b.type_id = p.blueprint_id
                WHERE p.activity_id = ? AND t.published = 1 AND b.published = 1
                  AND NOT EXISTS (SELECT 1 FROM sde_industry_material m
                                  WHERE m.blueprint_id = p.blueprint_id AND m.activity_id = p.activity_id
                                    AND m.material_id = p.product_id)
                ORDER BY t.name COLLATE NOCASE
                """;
        return Queries.list(database, sql, "the blueprints", ps -> ps.setInt(1, IndustryActivity.MANUFACTURING),
                rs -> new BlueprintChoice(rs.getInt("blueprint_id"), rs.getString("name"),
                        rs.getString("group_name"), rs.getString("category_name"), rs.getString("meta_group")));
    }

    public Optional<IndustryActivity> activity(int blueprintId, int activityId) {
        String what = "blueprint " + blueprintId;
        Queries.Binder key = ps -> {
            ps.setInt(1, blueprintId);
            ps.setInt(2, activityId);
        };
        return database.read(what, ignored -> Queries.first(database,
                "SELECT time FROM sde_industry_activity WHERE blueprint_id = ? AND activity_id = ?", what, key,
                rs -> rs.getLong(1)).map(time -> {
            List<TypeQuantity> materials = Queries.list(database,
                    "SELECT material_id, quantity FROM sde_industry_material WHERE blueprint_id = ? "
                            + "AND activity_id = ? ORDER BY material_id", what, key, IndustryCatalogDao::quantity);
            List<TypeQuantity> products = new ArrayList<>();
            Map<Integer, Double> probabilities = new HashMap<>();
            Queries.each(database, "SELECT product_id, quantity, probability FROM sde_industry_product "
                    + "WHERE blueprint_id = ? AND activity_id = ?", what, key, rs -> {
                products.add(quantity(rs));
                Double probability = JdbcUtil.getNullableDouble(rs, "probability");
                if (probability != null) {
                    probabilities.put(rs.getInt("product_id"), probability);
                }
            });
            List<SkillRequirement> skills = Queries.list(database,
                    "SELECT skill_id, level FROM sde_industry_skill WHERE blueprint_id = ? AND activity_id = ?",
                    what, key, rs -> new SkillRequirement(rs.getInt(1), rs.getInt(2)));
            return new IndustryActivity(blueprintId, activityId, time, List.copyOf(materials), List.copyOf(products),
                    Map.copyOf(probabilities), List.copyOf(skills));
        }));
    }

    private static TypeQuantity quantity(ResultSet rs) throws SQLException {
        return new TypeQuantity(rs.getInt(1), rs.getLong(2));
    }

    private record Key(int blueprintId, int activityId) {
    }

    public Optional<IndustryActivity> producedBy(int typeId) {
        String sql = """
                SELECT p.blueprint_id, p.activity_id FROM sde_industry_product p
                JOIN sde_industry_type b ON b.type_id = p.blueprint_id
                WHERE p.product_id = ? AND p.activity_id IN (?, ?)
                ORDER BY b.published DESC, p.activity_id, p.blueprint_id LIMIT 1
                """;
        String what = "what makes type " + typeId;
        return database.read(what, ignored -> Queries.first(database, sql, what, ps -> {
            ps.setInt(1, typeId);
            ps.setInt(2, IndustryActivity.MANUFACTURING);
            ps.setInt(3, IndustryActivity.REACTION);
        }, rs -> new Key(rs.getInt(1), rs.getInt(2))).flatMap(key -> activity(key.blueprintId(), key.activityId())));
    }

    public List<IndustryActivity> reactionsUsing(Collection<Integer> materialIds) {
        String sql = """
                SELECT DISTINCT m.blueprint_id FROM sde_industry_material m
                JOIN sde_industry_type b ON b.type_id = m.blueprint_id
                WHERE m.activity_id = ? AND b.published = 1 AND m.material_id IN (%s)
                ORDER BY m.blueprint_id
                """.formatted(JdbcUtil.placeholders(materialIds.size()));
        String what = "the reactions that use an item";
        return database.read(what, ignored -> Queries.list(database, sql, what, ps -> {
            ps.setInt(1, IndustryActivity.REACTION);
            JdbcUtil.setAll(ps, 2, materialIds);
        }, rs -> rs.getInt(1)).stream().map(blueprintId -> activity(blueprintId, IndustryActivity.REACTION))
                .flatMap(Optional::stream).toList());
    }

    public List<InventionSource> inventionSources(int blueprintId) {
        String sql = """
                SELECT p.blueprint_id, t.name, t.category_name FROM sde_industry_product p
                JOIN sde_industry_type t ON t.type_id = p.blueprint_id
                WHERE p.product_id = ? AND p.activity_id = ? AND t.published = 1
                  AND t.category_name IN ('Blueprint', 'Ancient Relics')
                ORDER BY CASE t.category_name WHEN 'Blueprint' THEN 0 ELSE 1 END, p.probability DESC, p.blueprint_id
                """;
        List<InventionSource> sources = Queries.list(database, sql, "how blueprint " + blueprintId + " is invented",
                ps -> {
                    ps.setInt(1, blueprintId);
                    ps.setInt(2, IndustryActivity.INVENTION);
                }, rs -> new InventionSource(rs.getInt("blueprint_id"), rs.getString("name"),
                        !"Blueprint".equals(rs.getString("category_name"))));
        if (!sources.isEmpty() && !sources.getFirst().relic()) {
            return List.of(sources.getFirst());
        }
        return sources;
    }

    public Map<Integer, String> names(Collection<Integer> typeIds) {
        Map<Integer, String> names = new HashMap<>();
        Queries.eachOf(database, "SELECT type_id, name FROM sde_industry_type WHERE type_id IN (%s)",
                "the item names", typeIds, rs -> names.put(rs.getInt("type_id"), rs.getString("name")));
        return names;
    }

    public Map<Integer, ItemKind> kinds() {
        return Map.copyOf(Queries.map(database,
                "SELECT type_id, group_id, category_id FROM sde_industry_type WHERE group_id > 0",
                "the item groups", rs -> rs.getInt(1), rs -> new ItemKind(rs.getInt(2), rs.getInt(3))));
    }

    public List<Decryptor> decryptors() {
        return Queries.list(database, """
                SELECT type_id, name, probability_multiplier, me_modifier, te_modifier, runs_modifier
                FROM sde_decryptor ORDER BY name
                """, "the decryptors", rs -> new Decryptor(rs.getInt(1), rs.getString(2), rs.getDouble(3),
                rs.getInt(4), rs.getInt(5), rs.getInt(6)));
    }
}
