package com.floyd.core.database;


import com.floyd.core.logging.ConsoleLoggerFactory;
import com.floyd.core.logging.Logger;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.plugin.java.JavaPlugin;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collections;
import java.util.Map;
import java.util.Properties;

public class DatabaseManager implements ConnectionProvider {

    public static final Logger logger = ConsoleLoggerFactory.get(DatabaseManager.class);

    public static DatabaseManager instance;

    private final JavaPlugin plugin;
    private DatabaseType type;
    private final HikariConfig config = new HikariConfig();
    private DataSource ds;
    private int poolSize;
    private String jdbcUrl;

    /**
     * Constructs a new DatabaseManager instance with the provided parameters.
     *
     * @param plugin the JavaPlugin instance
     * @param type   the type of the database (e.g., PGSQL, MYSQL, SQLITE)
     * @param host   the database host
     * @param port   the database port
     * @param name   the database name
     * @param user   the database user
     * @param pass   the database password
     */
    public DatabaseManager(JavaPlugin plugin, String type, String host, String port, String name, String user, String pass) throws IllegalArgumentException {
        this(plugin, type, host, port, name, user, pass, 10, Collections.emptyMap());
    }

    /**
     * Constructs a new DatabaseManager instance with a configurable pool size and extra JDBC
     * connection properties.
     * <p>
     * The extra properties are handed to the MySQL or PostgreSQL driver as connection properties,
     * which is required for example by MySQL 8 accounts using {@code caching_sha2_password} over a
     * non SSL connection ({@code allowPublicKeyRetrieval=true}). They are ignored for SQLite, whose
     * URL is a local file.
     *
     * @param plugin         the JavaPlugin instance
     * @param type           the type of the database (e.g. PGSQL, MYSQL, SQLITE), or its name
     * @param host           the database host
     * @param port           the database port
     * @param name           the database name (SQLite: the file name without {@code .db})
     * @param user           the database user
     * @param pass           the database password
     * @param poolSize       the connection pool size, must be positive
     * @param jdbcProperties extra JDBC connection properties, may be {@code null} or empty
     * @throws IllegalArgumentException when the type is unsupported or the pool size is invalid
     */
    public DatabaseManager(JavaPlugin plugin, String type, String host, String port, String name, String user,
                           String pass, int poolSize, Map<String, String> jdbcProperties) throws IllegalArgumentException {
        instance = this;
        this.plugin = plugin;
        set(type, host, port, name, user, pass, poolSize, jdbcProperties);
    }

    /**
     * Sets the database configuration parameters.
     *
     * @param type the type of the database (e.g., PGSQL, MYSQL, SQLITE)
     * @param host the database host
     * @param port the database port
     * @param name the database name
     * @param user the database user
     * @param pass the database password
     */
    public void set(String type, String host, String port, String name, String user, String pass, int poolSize) throws IllegalArgumentException {
        set(type, host, port, name, user, pass, poolSize, Collections.emptyMap());
    }

    /**
     * Sets the database configuration parameters, including the pool size and the extra JDBC
     * connection properties.
     *
     * @param type           the type of the database (e.g., PGSQL, MYSQL, SQLITE)
     * @param host           the database host
     * @param port           the database port
     * @param name           the database name
     * @param user           the database user
     * @param pass           the database password
     * @param poolSize       the connection pool size, must be positive
     * @param jdbcProperties extra JDBC connection properties, may be {@code null} or empty
     */
    public void set(String type, String host, String port, String name, String user, String pass, int poolSize,
                    Map<String, String> jdbcProperties) throws IllegalArgumentException {
        if (poolSize < 1) {
            throw new IllegalArgumentException("The connection pool size must be at least 1, got " + poolSize);
        }
        try {
            this.type = DatabaseType.valueOf(type.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unsupported database type: " + type, e);
        }
        // Normalize a null map so property application never sees null
        Map<String, String> properties = jdbcProperties == null ? Collections.emptyMap() : jdbcProperties;
        String dataFolder = plugin.getDataFolder().getAbsolutePath();
        this.jdbcUrl = buildJdbcUrl(this.type, host, port, name, dataFolder);
        this.poolSize = poolSize;
        switch (this.type) {
            case PGSQL -> config.setDriverClassName("org.postgresql.Driver");
            case SQLITE -> config.setDriverClassName("org.sqlite.JDBC");
            case MYSQL -> config.setDriverClassName("com.mysql.cj.jdbc.Driver");
        }
        config.setJdbcUrl(this.jdbcUrl);
        config.setUsername(user);
        config.setPassword(pass);
        config.setMaximumPoolSize(poolSize);
        config.setMinimumIdle(Math.min(2, poolSize));
        config.setIdleTimeout(60000);
        config.setConnectionTimeout(30000);
        config.setMaxLifetime(1800000);
        applyConnectionProperties(properties);
    }

    /**
     * Applies the extra JDBC parameters as driver connection properties, which every pooled
     * connection receives. Passing them as properties instead of URL query parameters sidesteps the
     * driver dependent percent encoding of values such as {@code sessionVariables=sql_mode=...}.
     *
     * @param properties the caller supplied JDBC parameters, never {@code null}
     */
    private void applyConnectionProperties(Map<String, String> properties) {
        Properties driverProperties = toDataSourceProperties(this.type, properties);
        for (String name : driverProperties.stringPropertyNames()) {
            config.addDataSourceProperty(name, driverProperties.getProperty(name));
        }
    }

    /**
     * Resolves the driver connection properties of a database type. Pure function, kept static so
     * the mapping can be asserted without a driver on the classpath.
     * <p>
     * SQLite ignores the caller supplied parameters because its URL addresses a local file, but it
     * always receives the pragmas that make the single file safe for concurrent use. Handing them
     * to the driver makes HikariCP set them on every new connection instead of only the first one
     * a reconnect grabbed: {@code journal_mode} is persisted in the file, {@code busy_timeout} and
     * {@code synchronous} are per connection.
     *
     * @param type       the database type
     * @param properties the caller supplied JDBC parameters, never {@code null}
     * @return the driver connection properties
     */
    static Properties toDataSourceProperties(DatabaseType type, Map<String, String> properties) {
        Properties driverProperties = new Properties();
        if (type == DatabaseType.SQLITE) {
            driverProperties.setProperty("journal_mode", "WAL");
            driverProperties.setProperty("busy_timeout", "5000");
            driverProperties.setProperty("synchronous", "NORMAL");
            return driverProperties;
        }
        for (Map.Entry<String, String> entry : properties.entrySet()) {
            driverProperties.setProperty(entry.getKey(), entry.getValue());
        }
        return driverProperties;
    }

    /**
     * Builds the JDBC URL of a database type. Pure function, kept static so the URL rules can be
     * asserted without a Bukkit runtime. Extra connection properties are not part of the URL; they
     * are handed to the driver as connection properties by {@link #applyConnectionProperties}.
     *
     * @param type       the database type
     * @param host       the host
     * @param port       the port
     * @param name       the database name (SQLite: file name without extension)
     * @param dataFolder the plugin data folder used by SQLite
     * @return the JDBC URL
     */
    public static String buildJdbcUrl(DatabaseType type, String host, String port, String name, String dataFolder) {
        return switch (type) {
            case PGSQL -> "jdbc:postgresql://" + host + ":" + port + "/" + name;
            case MYSQL -> "jdbc:mysql://" + host + ":" + port + "/" + name;
            case SQLITE -> "jdbc:sqlite:" + dataFolder + "/" + name + ".db";
        };
    }

    public void reconnect() {
        if (ds != null) {
            close();
        }
        this.ds = new HikariDataSource(config);
    }

    @Override
    public Connection getConnection() throws SQLException {
        if (ds == null) {
            reconnect();
        }
        return ds.getConnection();
    }

    /**
     * Closes the database connection if it is open.
     */
    public void close() {
        if (ds instanceof AutoCloseable) {
            try {
                ((AutoCloseable) ds).close();
            } catch (Exception e) {
                logger.error("Failed to close database connection", e);
            }
        }
        this.ds = null;
    }

    /**
     * Returns the type of the database.
     *
     * @return the type of the database
     */
    @Override
    public DatabaseType getType() {
        return type;
    }

    /**
     * Returns the configured connection pool size.
     *
     * @return the pool size
     */
    public int getPoolSize() {
        return poolSize;
    }

    /**
     * Returns the JDBC URL currently in use.
     *
     * @return the JDBC URL
     */
    public String jdbcUrl() {
        return jdbcUrl;
    }
}
