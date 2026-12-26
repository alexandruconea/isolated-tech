package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.model.NpcType;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;

public final class NpcTypeDao {

    private final Database database;

    public NpcTypeDao(Database database) {
        this.database = database;
    }

    public void replaceAll(List<NpcType> types) {
        String insertSql = "INSERT INTO sde_npc_type(type_id, type_name, group_id, group_name) VALUES (?, ?, ?, ?)";
        database.transaction("Failed to replace the NPC type catalog", connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute("DELETE FROM sde_npc_type");
            }
            try (PreparedStatement ps = connection.prepareStatement(insertSql)) {
                for (NpcType type : types) {
                    ps.setInt(1, type.typeId());
                    ps.setString(2, type.typeName());
                    ps.setInt(3, type.groupId());
                    ps.setString(4, type.groupName());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    public List<NpcType> listAll() {
        return Queries.list(database, "SELECT type_id, type_name, group_id, group_name FROM sde_npc_type",
                "the NPC types", rs -> new NpcType(rs.getInt("type_id"), rs.getString("type_name"),
                        rs.getInt("group_id"), rs.getString("group_name")));
    }
}
