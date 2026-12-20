package com.campusresolve.config;

/**
 * Database connection configuration.
 * Defaults to zero-configuration local SQLite storage.
 * Optional MySQL support is activated purely through environment variables.
 */
public final class DatabaseConfig {

    public enum DbType {
        SQLITE,
        MYSQL
    }

    private final DbType dbType;
    private final String jdbcUrl;
    private final String username;
    private final String password;
    private final String displayTarget;

    private DatabaseConfig(DbType dbType, String jdbcUrl, String username, String password, String displayTarget) {
        this.dbType = dbType;
        this.jdbcUrl = jdbcUrl;
        this.username = username;
        this.password = password;
        this.displayTarget = displayTarget;
    }

    public static DatabaseConfig fromEnvironment() {
        String typeRaw = System.getenv("CAMPUSRESOLVE_DB_TYPE");
        if (typeRaw != null && typeRaw.trim().equalsIgnoreCase("mysql")) {
            String url = getenvOrDefault(
                    "CAMPUSRESOLVE_MYSQL_URL",
                    "jdbc:mysql://localhost:3306/campusresolve?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
            );
            String user = getenvOrDefault("CAMPUSRESOLVE_MYSQL_USER", "");
            String pass = getenvOrDefault("CAMPUSRESOLVE_MYSQL_PASSWORD", "");
            return new DatabaseConfig(DbType.MYSQL, url, user, pass, "MySQL (" + sanitizeUrl(url) + ")");
        }

        String sqlitePath = getenvOrDefault("CAMPUSRESOLVE_SQLITE_PATH", "data/campusresolve.db");
        return sqlite(sqlitePath);
    }

    public static DatabaseConfig sqlite(String filePath) {
        String path = (filePath == null || filePath.isBlank()) ? "data/campusresolve.db" : filePath.trim();
        return new DatabaseConfig(
                DbType.SQLITE,
                "jdbc:sqlite:" + path,
                null,
                null,
                "SQLite (" + path + ")"
        );
    }

    public static DatabaseConfig inMemorySqlite() {
        return new DatabaseConfig(
                DbType.SQLITE,
                "jdbc:sqlite::memory:",
                null,
                null,
                "SQLite (in-memory)"
        );
    }

    private static String getenvOrDefault(String key, String fallback) {
        String value = System.getenv(key);
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }

    private static String sanitizeUrl(String url) {
        int queryIdx = url.indexOf('?');
        return queryIdx > 0 ? url.substring(0, queryIdx) : url;
    }

    public DbType getDbType() {
        return dbType;
    }

    public String getJdbcUrl() {
        return jdbcUrl;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public String getDisplayTarget() {
        return displayTarget;
    }

    public boolean isMySql() {
        return dbType == DbType.MYSQL;
    }
}
