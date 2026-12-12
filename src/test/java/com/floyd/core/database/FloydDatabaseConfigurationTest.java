package com.floyd.core.database;

import com.floyd.core.BaseTest;
import com.floyd.core.FloydPlugin;
import com.floyd.core.database.orm.OrmOptions;
import com.floyd.core.database.orm.dialect.SqlDialect;
import com.floyd.core.database.orm.meta.EntityMetaRegistry;
import com.floyd.core.database.orm.session.SqlSessionFactory;
import com.floyd.core.database.orm.session.TransactionTemplate;
import com.floyd.core.database.orm.type.TypeHandlerRegistry;
import com.floyd.core.settings.PluginSettingsManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * Tests the JDBC parameter parsing and the bean wiring of {@link FloydDatabaseConfiguration}.
 *
 * @author floyd
 */
public class FloydDatabaseConfigurationTest extends BaseTest {

    @TempDir
    Path tempDir;

    @Test
    public void testParseProperties() {
        Map<String, String> properties = FloydDatabaseConfiguration.parseProperties(
                "useSSL=false&allowPublicKeyRetrieval=true");

        assertEquals(2, properties.size());
        assertEquals("false", properties.get("useSSL"));
        assertEquals("true", properties.get("allowPublicKeyRetrieval"));
    }

    @Test
    public void testParsePropertiesKeepsValueWithEquals() {
        Map<String, String> properties = FloydDatabaseConfiguration.parseProperties("a=b=c");

        assertEquals(1, properties.size());
        assertEquals("b=c", properties.get("a"));
    }

    @Test
    public void testParsePropertiesIgnoresBlankSegmentsAndKeys() {
        Map<String, String> properties = FloydDatabaseConfiguration.parseProperties(" &&x=1& =2&novalue&");

        assertEquals(1, properties.size());
        assertEquals("1", properties.get("x"));
    }

    @Test
    public void testParsePropertiesNullAndEmpty() {
        assertTrue(FloydDatabaseConfiguration.parseProperties(null).isEmpty());
        assertTrue(FloydDatabaseConfiguration.parseProperties("   ").isEmpty());
    }

    @Test
    public void testConfigurationIsNotAComponent() {
        // 位于被所有插件扫描的 com.floyd.core 下，加注解会让未启用的插件也激活数据库
        assertFalse(FloydDatabaseConfiguration.class
                .isAnnotationPresent(org.springframework.stereotype.Component.class));
        assertFalse(FloydDatabaseConfiguration.class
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

    private void runContext(java.util.function.Consumer<AnnotationConfigApplicationContext> asserts,
                            Class<?>... extraConfigs) {
        PluginSettingsManager settings = mockSettings();
        try (MockedStatic<FloydPlugin> mocked = mockStatic(FloydPlugin.class)) {
            FloydPlugin plugin = mock(FloydPlugin.class);
            when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
            mocked.when(FloydPlugin::instance).thenReturn(plugin);
            try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
                context.registerBean(PluginSettingsManager.class, () -> settings);
                context.register(FloydDatabaseConfiguration.class);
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
}
