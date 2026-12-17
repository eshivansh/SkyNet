package com.skynet.db;

import java.io.FileReader;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Reads the MySQL URL, user and password from db.properties and opens JDBC connections.
 * The password stays in that file (which is in .gitignore), never in the code.
 */
public class DatabaseConnection {
    public static final String CONFIG_FILE = "db.properties";
    public static final String DRIVER_CLASS = "com.mysql.cj.jdbc.Driver";

    private final String url;
    private final String user;
    private final String password;

    public DatabaseConnection() throws IOException, ClassNotFoundException {
        Properties props = new Properties();
        try (FileReader reader = new FileReader(CONFIG_FILE)) {
            props.load(reader);
        }
        url = props.getProperty("db.url");
        user = props.getProperty("db.user");
        password = props.getProperty("db.password", "");
        if (url == null || url.trim().isEmpty() || user == null || user.trim().isEmpty()) {
            throw new IOException("db.url and db.user must be set in " + CONFIG_FILE + ".");
        }
        // loads the MySQL driver class; fails early if the jar in lib/ is not on the classpath
        Class.forName(DRIVER_CLASS);
    }

    /** A new connection each time; callers close it with try-with-resources. */
    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }
}
