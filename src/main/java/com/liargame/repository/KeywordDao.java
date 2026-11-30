package com.liargame.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import org.springframework.stereotype.Repository;

import com.liargame.dto.KeywordDto;


@Repository
public class KeywordDao {
    private final DBConnector connector;

    public KeywordDao(DBConnector connector) {
        this.connector = connector;
    }
    
 // 난이도에 맞는 제시어를 카테고리와 함께 랜덤으로 하나 가져옴
    public KeywordDto pickRandomKeyword(String difficulty) throws SQLException {
    	/*	흐름
    	1. SQL 문장 준비
    	2. connector.getConnection()으로 DB 연결 꺼내기
    	3. ? 자리에 난이도 넣기
    	4. 실행해서 결과 받기
    	5. 결과가 있으면 KeywordDto에 담아서 돌려주기
        */
    	String sql = "SELECT k.keyword_id, k.category_id, c.category, k.keyword, k.difficulty "
                   + "FROM keywords k "
                   + "JOIN categories c ON k.category_id = c.category_id "
                   + "WHERE k.difficulty = ? "
                   + "ORDER BY RAND() LIMIT 1";

        try (Connection conn = connector.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, difficulty);   // 첫 번째 ? 자리에 난이도 넣기

            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    KeywordDto dto = new KeywordDto();
                    dto.setKeywordId(rs.getInt("keyword_id"));
                    dto.setKeyword(rs.getString("keyword"));
                    dto.setCategoryId(rs.getInt("category_id"));
                    dto.setCategory(rs.getString("category"));
                    dto.setDifficulty(rs.getString("difficulty"));
                    return dto;
                }
            }
        }
        return null;   // 해당 난이도 제시어가 하나도 없을 때
    }
    
}
