package com.smartstay.dao;

import com.smartstay.model.RoomType;

import java.sql.ResultSet;
import java.sql.SQLException;

/** Read-only access to the room packages (Table 1). */
public class RoomTypeDao extends AbstractJdbcDao<RoomType, String> {

    /** Column list reused by queries that join room_types (alias t). */
    static final String COLUMNS = "t.type_code, t.display_name, t.daily_rate, t.complimentary_breakfast, "
            + "t.extra_guest_charge, t.tax_rate, t.base_capacity, t.max_occupancy";

    @Override
    protected RoomType mapRow(ResultSet resultSet) throws SQLException {
        return new RoomType(
                resultSet.getString("type_code"),
                resultSet.getString("display_name"),
                resultSet.getBigDecimal("daily_rate"),
                resultSet.getBoolean("complimentary_breakfast"),
                resultSet.getBigDecimal("extra_guest_charge"),
                resultSet.getBigDecimal("tax_rate"),
                resultSet.getInt("base_capacity"),
                resultSet.getInt("max_occupancy"));
    }

    @Override
    protected String selectAllSql() {
        return "SELECT " + COLUMNS + " FROM room_types t ORDER BY t.daily_rate";
    }

    @Override
    protected String selectByIdSql() {
        return "SELECT " + COLUMNS + " FROM room_types t WHERE t.type_code = ?";
    }
}
