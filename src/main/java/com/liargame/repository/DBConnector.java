package com.liargame.repository;

import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;

import org.springframework.stereotype.Component;


@Component  //Spring에게 "이 클래스는 서버 전체에 하나만 만들어서 필요한 곳에 넣어줘"라고 알려준다.
public class DBConnector {
    private final DataSource dataSource;

    public DBConnector(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }
}
