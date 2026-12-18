package com.skynet.db;

import java.io.FileReader;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

// reads db.properties (MySQL address, user and password) and opens JDBC connections
public class DatabaseConnection {
    public static final String CONFIG_FILE = "db.properties";
    public static final String DRIVER_CLASS = "com.mysql.cj.jdbc.Driver";

    private final String url;
    private final String user;
    private final String password;

    // typedPassword is used instead of the one in db.properties, unless it is null
    public DatabaseConnection(String typedPassword) throws IOException, ClassNotFoundException {
        Properties props = new Properties();
        try (FileReader reader = new FileReader(CONFIG_FILE)) {
            props.load(reader);
        }
        url = props.getProperty("db.url");
        user = props.getProperty("db.user");
        password = typedPassword != null ? typedPassword : props.getProperty("db.password", "");
        if (url == null || url.trim().isEmpty() || user == null || user.trim().isEmpty()) {
            throw new IOException("db.url and db.user must be set in " + CONFIG_FILE + ".");
        }
        Class.forName(DRIVER_CLASS);
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }
}
