package com.bbdemo;

import java.sql.*;

public class DatabaseConfig {
    private static Connection connection;

    public static synchronized Connection getConnection() {
        try {
            if (connection == null || connection.isClosed() || !connection.isValid(2)) {
                String url = System.getenv("BB_DB_URL");
                String user = System.getenv("BB_DB_USER");
                String password = System.getenv("BB_DB_PASSWORD");

                if (url == null) url = "jdbc:mariadb://localhost:3306/bb_demo";
                if (user == null) user = "bb_user";
                if (password == null) password = "bb_password";

                Class.forName("org.mariadb.jdbc.Driver");
                connection = DriverManager.getConnection(url, user, password);
            }
        } catch (ClassNotFoundException e) {
            throw new DatabaseException("MariaDB JDBC driver not found", e);
        } catch (SQLException e) {
            throw new DatabaseException("Failed to connect to database", e);
        }
        return connection;
    }
}
