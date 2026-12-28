package com.evefarm.db.dao;

import com.evefarm.model.Corporation;

import java.sql.ResultSet;
import java.sql.SQLException;

record Owner(long id, String name, boolean corporation) {

    static Owner character(ResultSet rs) throws SQLException {
        return new Owner(rs.getLong("character_id"), rs.getString("character_name"), false);
    }

    static Owner corporation(ResultSet rs) throws SQLException {
        long id = rs.getLong("corporation_id");
        return new Owner(id, new Corporation(id, rs.getString("corporation_name"), rs.getString("ticker")).label(),
                true);
    }

    Owner and(String detail) {
        return detail == null ? this : new Owner(id, name + " · " + detail, corporation);
    }
}
