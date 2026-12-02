package com.liargame.repository;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Repository;

import com.liargame.dto.RoomDto;
import com.liargame.model.Difficulty;
import com.liargame.model.GameMode;
import com.liargame.model.RoomState;


@Repository
public class RoomRepository {
	
	
	private final DBConnector dbConnector;

    public RoomRepository(DBConnector dbConnector) {
        this.dbConnector = dbConnector;
    }
	
    
    public int insertRoom(RoomDto dto) throws SQLException {

        String sql = """
            INSERT INTO rooms
            (title, game_mode, difficulty, max_players,
             current_players, is_public, password, state)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

        try (
            Connection conn = dbConnector.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)
        ) {

        	pstmt.setString(1, dto.getTitle());
        	pstmt.setString(2, dto.getGameMode().name());
        	pstmt.setString(3, dto.getDifficulty().name());
        	pstmt.setInt(4, dto.getMaxPlayers());
        	pstmt.setInt(5, dto.getCurrentPlayers());
        	pstmt.setBoolean(6, dto.isPublic());
        	pstmt.setString(7, dto.getPassword());
        	pstmt.setString(8, dto.getState().name());

            pstmt.executeUpdate();

            try (ResultSet rs = pstmt.getGeneratedKeys()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }

            throw new SQLException("방 ID 생성 실패");
        }
    }
    
    public void deleteRoom(int roomId) throws SQLException {

        String sql = "DELETE FROM rooms WHERE room_id = ?";

        try (
            Connection conn = dbConnector.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql)
        ) {
            pstmt.setInt(1, roomId);
            pstmt.executeUpdate();
        }
    }
    
    
    public void updateState(int roomId, RoomState state)
            throws SQLException {

        String sql = "UPDATE rooms SET state = ? WHERE room_id = ?";

        try (
            Connection conn = dbConnector.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql)
        ) {
            pstmt.setString(1, state.name());
            pstmt.setInt(2, roomId);

            pstmt.executeUpdate();
        }
    }
    
    
    public void updatePlayerCount(int roomId, int playerCount)
            throws SQLException {

        String sql = """
            UPDATE rooms
            SET current_players = ?
            WHERE room_id = ?
            """;

        try (
            Connection conn = dbConnector.getConnection();
            PreparedStatement pstmt = conn.prepareStatement(sql)
        ) {
            pstmt.setInt(1, playerCount);
            pstmt.setInt(2, roomId);

            int result = pstmt.executeUpdate();

            System.out.println("DB 갱신 행 수: " + result);
        }
    }
    
    // 방 목록 로비 화면에서 출력하기 위해
	public List<RoomDto> getAllRooms() throws SQLException {

	    List<RoomDto> result = new ArrayList<>();

	    String sql = "SELECT * FROM rooms";

	    try (
	        Connection conn = dbConnector.getConnection();
	        PreparedStatement pstmt = conn.prepareStatement(sql);
	        ResultSet rs = pstmt.executeQuery()
	    ) {
	        while (rs.next()) {

	            RoomDto dto = new RoomDto();

	            dto.setRoomId(rs.getInt("room_id"));
	            dto.setTitle(rs.getString("title"));

	            dto.setGameMode(
	                GameMode.valueOf(rs.getString("game_mode"))
	            );

	            dto.setDifficulty(
	                Difficulty.valueOf(rs.getString("difficulty"))
	            );

	            dto.setMaxPlayers(rs.getInt("max_players"));
	            dto.setCurrentPlayers(rs.getInt("current_players"));
	            dto.setPublic(rs.getBoolean("is_public"));

	            dto.setState(
	                RoomState.valueOf(rs.getString("state"))
	            );

	            result.add(dto);
	        }
	    }

	    return result;
	}
	
	// 사용할 때 주의.....
	public void resetRooms() throws SQLException {

	    String sql = "DELETE FROM rooms";
	    String resetSql = "ALTER TABLE rooms AUTO_INCREMENT = 1";

	    try (
	        Connection conn = dbConnector.getConnection();
	        PreparedStatement pstmt = conn.prepareStatement(sql);
	    	PreparedStatement resetPstmt = conn.prepareStatement(resetSql)
	    ) {
	        pstmt.executeUpdate();
	        resetPstmt.executeUpdate();
	    }
	}

}
