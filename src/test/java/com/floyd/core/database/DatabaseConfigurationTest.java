package com.floyd.core.database;

import com.floyd.core.BaseTest;
import com.floyd.core.FloydPlugin;
import com.floyd.core.database.orm.OrmOptions;
import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.id.IdGenerator;
import com.floyd.core.database.orm.meta.EntityMetaRegistry;
import com.floyd.core.database.orm.session.SqlSession;
import com.floyd.core.database.orm.session.SqlSessionFactory;
import com.floyd.core.database.orm.session.TransactionTemplate;
import com.floyd.core.database.orm.support.TestEntities;
import com.floyd.core.database.orm.type.TypeHandlerRegistry;
import com.floyd.core.settings.PluginSettingsManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;

import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * Tests the JDBC parameter parsing and the bean wiring of {@link DatabaseConfiguration}.
 *
 * @author floyd
 */
public class DatabaseConfigurationTest extends BaseTest {

    @TempDir
    Path tempDir;

    @Test
    public void testParseProperties() {
        Map<String, String> properties = DatabaseConfiguration.parseProperties(
                "useSSL=false&allowPublicKeyRetrieval=true");

        assertEquals(2, properties.size());
        assertEquals("false", properties.get("useSSL"));
        assertEquals("true", properties.get("allowPublicKeyRetrieval"));
    }

    @Test
    public void testParsePropertiesKeepsValueWithEquals() {
        Map<String, String> properties = DatabaseConfiguration.parseProperties("a=b=c");

        assertEquals(1, properties.size());
        assertEquals("b=c", properties.get("a"));
    }

    @Test
    public void testParsePropertiesIgnoresBlankSegmentsAndKeys() {
        Map<String, String> properties = DatabaseConfiguration.parseProperties(" &&x=1& =2&novalue&");

        assertEquals(1, properties.size());
        assertEquals("1", properties.get("x"));
    }

    @Test
    public void testParsePropertiesNullAndEmpty() {
        assertTrue(DatabaseConfiguration.parseProperties(null).isEmpty());
        assertTrue(DatabaseConfiguration.parseProperties("   ").isEmpty());
    }

    @Test
    public void testConfigurationIsNotAComponent() {
        // 位于被所有插件扫描的 com.floyd.core 下，加注解会让未启用的插件也激活数据库
        assertFalse(DatabaseConfiguration.class
                .isAnnotationPresent(org.springframework.stereotype.Component.class));
        assertFalse(DatabaseConfiguration.class
                .isAnnotationPresent(org.springframework.context.annotation.Configuration.class));
    }

    @Test
    public void testWiresTheWholeDatabaseStack() {
        runContext(context -> {
            assertNotNull(context.getBean(DatabaseManager.class));
            assertEquals(DatabaseType.SQLITE, context.getBean(SqlDialect.class).type());
            assertNotNull(context.getBean(TypeHandlerRegistry.class));
            assertNotNull(context.getBean(EntityMetaRegistry.class));
            SqlSessionFactory factory = context.getBean(SqlSessionFactory.class);
            assertNotNull(factory);
            assertEquals(500, factory.batchSize());
            assertSame(factory.transactionTemplate(), context.getBean(TransactionTemplate.class));
        });
    }

    @Test
    public void testOrmOptionsCustomisesTheFactory() {
        runContext(context ->
                assertEquals(10, context.getBean(SqlSessionFactory.class).batchSize()), CustomOptionsConfig.class);
    }

    @Test
    public void testOrmOptionsCustomIdGeneratorIsUsedForAssignedIds() {
        runContext(context -> {
            SqlSessionFactory factory = context.getBean(SqlSessionFactory.class);
            try (SqlSession session = factory.openSession()) {
                session.execute("CREATE TABLE player_home (id INTEGER PRIMARY KEY, owner TEXT, world TEXT)");
                TestEntities.Home home = new TestEntities.Home();
                home.setOwner(UUID.randomUUID());
                home.setWorld("world");
                session.insert(home);

                assertEquals(123456789L, home.getId());
            }
        }, CustomIdGeneratorConfig.class);
    }

    private void runContext(java.util.function.Consumer<AnnotationConfigApplicationContext> asserts,
                            Class<?>... extraConfigs) {
        PluginSettingsManager settings = mockSettings();
        try (MockedStatic<FloydPlugin> mocked = mockStatic(FloydPlugin.class)) {
            FloydPlugin plugin = mock(FloydPlugin.class);
            when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
            mocked.when(FloydPlugin::instance).thenReturn(plugin);
            try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
                context.registerBean(PluginSettingsManager.class, () -> settings);
                context.register(DatabaseConfiguration.class);
                if (extraConfigs.length > 0) {
                    context.register(extraConfigs);
                }
                context.refresh();
                asserts.accept(context);
            }
        }
    }

    private static PluginSettingsManager mockSettings() {
        PluginSettingsManager settings = mock(PluginSettingsManager.class);
        when(settings.getProperty(DatabaseSettings.TYPE)).thenReturn("SQLITE");
        when(settings.getProperty(DatabaseSettings.HOST)).thenReturn("127.0.0.1");
        when(settings.getProperty(DatabaseSettings.PORT)).thenReturn("3306");
        when(settings.getProperty(DatabaseSettings.NAME)).thenReturn("test");
        when(settings.getProperty(DatabaseSettings.USER)).thenReturn("sa");
        when(settings.getProperty(DatabaseSettings.PASSWORD)).thenReturn("");
        when(settings.getProperty(DatabaseSettings.POOL_SIZE)).thenReturn(10);
        when(settings.getProperty(DatabaseSettings.JDBC_PROPERTIES)).thenReturn("");
        return settings;
    }

    static class CustomOptionsConfig {

        @Bean
        OrmOptions ormOptions() {
            return new OrmOptions(2L, 3L, 10);
        }
    }

    static class CustomIdGeneratorConfig {

        @Bean
        OrmOptions ormOptions() {
            IdGenerator<Long> idGenerator = () -> 123456789L;
            return new OrmOptions(2L, 3L, 10, idGenerator);
        }
    }
}
