package com.smartstay.dao;

import com.smartstay.model.BedType;
import com.smartstay.model.Room;
import com.smartstay.model.RoomStatus;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Room records, joined with their room type. */
public class RoomDao extends AbstractJdbcDao<Room, String> {

    /** Column list reused by queries that join rooms (alias r) and room_types (alias t). */
    static final String COLUMNS = "r.room_id, r.bed_type, r.status AS room_status, r.is_active, "
            + RoomTypeDao.COLUMNS;

    private static final String SELECT_ROOMS =
            "SELECT " + COLUMNS + " FROM rooms r JOIN room_types t ON t.type_code = r.type_code";

    private final RoomTypeDao roomTypeDao = new RoomTypeDao();

    /** Rooms that have not been removed, ordered by room ID. */
    public List<Room> findAllActive() {
        return queryList(SELECT_ROOMS + " WHERE r.is_active = TRUE ORDER BY r.room_id");
    }

    /** Reads a room and LOCKS its row until the transaction ends (SELECT ... */
    public Optional<Room> lockById(Connection connection, String roomId) throws SQLException {
        List<Room> rooms = queryList(connection, SELECT_ROOMS + " WHERE r.room_id = ? FOR UPDATE", roomId);
        return rooms.isEmpty() ? Optional.empty() : Optional.of(rooms.get(0));
    }

    public void insert(Connection connection, Room room) throws SQLException {
        executeUpdate(connection,
                "INSERT INTO rooms (room_id, type_code, bed_type, status, is_active) VALUES (?, ?, ?, ?, ?)",
                room.getRoomId(), room.getRoomType().getTypeCode(), room.getBedType(), room.getStatus(),
                room.isActive());
    }

    /** Returns the number of rows changed (0 = room not found). */
    public int update(Connection connection, Room room) throws SQLException {
        return executeUpdate(connection,
                "UPDATE rooms SET type_code = ?, bed_type = ?, status = ? WHERE room_id = ? AND is_active = TRUE",
                room.getRoomType().getTypeCode(), room.getBedType(), room.getStatus(), room.getRoomId());
    }

    public int updateStatus(Connection connection, String roomId, RoomStatus status) throws SQLException {
        return executeUpdate(connection,
                "UPDATE rooms SET status = ? WHERE room_id = ? AND is_active = TRUE", status, roomId);
    }

    /** Soft delete: the row stays so past reservations and invoices remain valid. */
    public void deactivate(Connection connection, String roomId) throws SQLException {
        executeUpdate(connection, "UPDATE rooms SET is_active = FALSE WHERE room_id = ?", roomId);
    }

    @Override
    protected Room mapRow(ResultSet resultSet) throws SQLException {
        Room room = new Room(
                resultSet.getString("room_id"),
                roomTypeDao.mapRow(resultSet),
                BedType.valueOf(resultSet.getString("bed_type")),
                RoomStatus.valueOf(resultSet.getString("room_status")));
        room.setActive(resultSet.getBoolean("is_active"));
        return room;
    }

    @Override
    protected String selectAllSql() {
        return SELECT_ROOMS + " ORDER BY r.room_id";
    }

    @Override
    protected String selectByIdSql() {
        return SELECT_ROOMS + " WHERE r.room_id = ?";
    }
}
