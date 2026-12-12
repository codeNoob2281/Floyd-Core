package com.floyd.core.database;

import ch.jalu.configme.Comment;
import ch.jalu.configme.properties.IntegerProperty;
import ch.jalu.configme.properties.StringProperty;
import com.floyd.core.settings.PluginSettingsHolder;
import org.jetbrains.annotations.NotNull;

import static ch.jalu.configme.properties.PropertyInitializer.newProperty;

/**
 * Database configuration owned by the framework.
 * <p>
 * Deliberately not a {@code @Component}: it is registered as a bean by
 * {@link FloydDatabaseConfiguration} only for a plugin annotated with {@link EnableDatabase}.
 * Registering it globally would make every plugin generate the {@code database.*} keys in its
 * config file even when it never touches a database.
 *
 * @author floyd
 */
public class DatabaseSettings implements PluginSettingsHolder {

    /**
     * 存储类型：SQLITE / MYSQL / PGSQL（大小写不敏感）
     */
    @Comment("Storage backend: SQLITE (single server) / MYSQL / PGSQL (cross-server)")
    public static @NotNull StringProperty TYPE = newProperty("database.type", "SQLITE");

    /**
     * 数据库主机（MYSQL / PGSQL 生效）
     */
    @Comment("MySQL / PostgreSQL host")
    public static @NotNull StringProperty HOST = newProperty("database.host", "127.0.0.1");

    /**
     * 数据库端口（MYSQL / PGSQL 生效）
     */
    @Comment("MySQL / PostgreSQL port")
    public static @NotNull StringProperty PORT = newProperty("database.port", "3306");

    /**
     * 数据库名；SQLite 下为插件数据目录内的文件名（不含 .db）
     */
    @Comment("Database name. For SQLITE it is the file name under the plugin data folder (no .db suffix)")
    public static @NotNull StringProperty NAME = newProperty("database.name", "floyd");

    /**
     * 数据库账号
     */
    @Comment("Database user")
    public static @NotNull StringProperty USER = newProperty("database.user", "root");

    /**
     * 数据库密码
     */
    @Comment("Database password")
    public static @NotNull StringProperty PASSWORD = newProperty("database.password", "");

    /**
     * Extra JDBC connection properties for the MySQL / PostgreSQL driver (key=value pairs joined by &amp;)
     */
    @Comment({
            "Extra JDBC connection properties for MySQL / PostgreSQL (key=value pairs joined by &).",
            "Left empty by default so the driver stays secure and self contained. Add",
            "allowPublicKeyRetrieval=true when a MySQL 8 account using caching_sha2_password over a",
            "non SSL connection reports 'Public Key Retrieval is not allowed'. Prefer sslMode (for",
            "example sslMode=DISABLED or sslMode=PREFERRED) over the deprecated useSSL."
    })
    public static @NotNull StringProperty JDBC_PROPERTIES =
            newProperty("database.jdbc-properties", "");

    /**
     * 连接池大小；SQLite 会被强制为 1
     */
    @Comment("Connection pool size. SQLite is forced to 1 (single writer) regardless of this value")
    public static @NotNull IntegerProperty POOL_SIZE = newProperty("database.pool-size", 10);
}
