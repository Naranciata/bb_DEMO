package com.bbdemo;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLTransientConnectionException;
import java.net.SocketException;

public class DatabaseConfig {
    /** Opens and validates a new connection for each caller. Callers own and must close it. */
    public static Connection getConnection() {
        try {
            String url = System.getenv("BB_DB_URL");
            String user = System.getenv("BB_DB_USER");
            String password = System.getenv("BB_DB_PASSWORD");

            if (url == null) url = "jdbc:mariadb://localhost:3306/bb_demo";
            if (user == null) user = "bb_user";
            if (password == null) password = "bb_password";

            Class.forName("org.mariadb.jdbc.Driver");
            Connection connection = DriverManager.getConnection(url, user, password);
            if (connection.isClosed() || !connection.isValid(2)) {
                connection.close();
                throw new SQLException("MariaDB returned an invalid connection");
            }
            return connection;
        } catch (ClassNotFoundException e) {
            throw new DatabaseException("MariaDB JDBC driver not found", e);
        } catch (SQLException e) {
            throw new DatabaseException("Failed to connect to database", e);
        }
    }

    static boolean isConnectionFailure(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current instanceof SQLNonTransientConnectionException || current instanceof SQLTransientConnectionException || current instanceof SocketException) return true;
            if (current instanceof SQLException sql) {
                if (sql.getSQLState() != null && sql.getSQLState().startsWith("08")) return true;
                for (SQLException next = sql.getNextException(); next != null && next != sql; next = next.getNextException()) {
                    if (next.getSQLState() != null && next.getSQLState().startsWith("08")) return true;
                    if (next instanceof SQLNonTransientConnectionException || next instanceof SQLTransientConnectionException) return true;
                }
            }
        }
        return false;
    }
}
