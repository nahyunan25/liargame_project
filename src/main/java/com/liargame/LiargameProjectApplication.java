
package com.liargame;

import java.sql.Connection;
import javax.sql.DataSource;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootApplication
public class LiargameProjectApplication {

    public static void main(String[] args) {

        ConfigurableApplicationContext context =
            SpringApplication.run(
                LiargameProjectApplication.class, args);

        DataSource dataSource =
            context.getBean(DataSource.class);

        try (Connection conn = dataSource.getConnection()) {

            System.out.println("DB 연결 성공!");
            System.out.println("DB 이름: " + conn.getCatalog());

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}