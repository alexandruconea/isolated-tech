package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.MarketTree;

import java.sql.Statement;

public final class MarketTreeDao {

    private static final String THE_GROUPS = "the groups of the market";

    private final Database database;

    public MarketTreeDao(Database database) {
        this.database = database;
    }

    public void replaceAll(MarketTree tree) {
        database.transaction("Failed to save " + THE_GROUPS, connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute("DELETE FROM sde_market_item");
                statement.execute("DELETE FROM sde_market_group");
            }
            Queries.saveAll(connection, "INSERT INTO sde_market_group(group_id, parent_id, name) VALUES (?, ?, ?)",
                    tree.groups(), (ps, group) -> {
                        ps.setInt(1, group.id());
                        JdbcUtil.setNullable(ps, 2, group.parentId());
                        ps.setString(3, group.name());
                    });
            Queries.saveAll(connection, """
                    INSERT INTO sde_market_item(type_id, group_id, name, volume) VALUES (?, ?, ?, ?)
                    """, tree.items(), (ps, item) -> {
                        ps.setInt(1, item.typeId());
                        ps.setInt(2, item.groupId());
                        ps.setString(3, item.name());
                        ps.setDouble(4, item.volume());
                    });
        });
    }

    public MarketTree load() {
        return database.read(THE_GROUPS, ignored -> new MarketTree(
                Queries.list(database, "SELECT group_id, parent_id, name FROM sde_market_group", THE_GROUPS,
                        rs -> new MarketTree.Group(rs.getInt("group_id"), JdbcUtil.getNullableInt(rs, "parent_id"),
                                rs.getString("name"))),
                Queries.list(database, "SELECT type_id, group_id, name, volume FROM sde_market_item", THE_GROUPS,
                        rs -> new MarketTree.Item(rs.getInt("type_id"), rs.getInt("group_id"), rs.getString("name"),
                                rs.getDouble("volume")))));
    }
}
