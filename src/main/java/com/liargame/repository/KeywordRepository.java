package com.liargame.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Repository;

import com.liargame.dto.KeywordDto;


@Repository
public class KeywordRepository {
    private final DBConnector connector;

    public KeywordRepository(DBConnector connector) {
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
    
    // 전체 카테고리 번호 목록 (PickRandom이 이 중 하나를 랜덤으로 고름)
    public List<Integer> getCategoryIds() throws SQLException {
        List<Integer> categoryIds = new ArrayList<>();
        String sql = "SELECT category_id FROM categories ORDER BY category_id";

        try (Connection conn = connector.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {

            while (rs.next()) {
                categoryIds.add(rs.getInt("category_id"));
            }
        }
        return categoryIds;
    }

    // 해당 카테고리·난이도의 제시어 전체 목록 (PickRandom이 이 중 하나를 랜덤으로 고름)
    public List<KeywordDto> getKeywords(int categoryId, String difficulty) throws SQLException {
        List<KeywordDto> keywords = new ArrayList<>();
        String sql = "SELECT k.keyword_id, k.category_id, c.category, k.keyword, k.difficulty "
                   + "FROM keywords k "
                   + "JOIN categories c ON k.category_id = c.category_id "
                   + "WHERE k.category_id = ? AND k.difficulty = ? "
                   + "ORDER BY k.keyword_id";

        try (Connection conn = connector.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, categoryId);      // 첫 번째 ? 자리에 카테고리 번호
            pstmt.setString(2, difficulty);   // 두 번째 ? 자리에 난이도

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    KeywordDto dto = new KeywordDto();
                    dto.setKeywordId(rs.getInt("keyword_id"));
                    dto.setCategoryId(rs.getInt("category_id"));
                    dto.setCategory(rs.getString("category"));
                    dto.setKeyword(rs.getString("keyword"));
                    dto.setDifficulty(rs.getString("difficulty"));
                    keywords.add(dto);
                }
            }
        }
        return keywords;
    }
    
    
}
