package com.floyd.core.database.orm.session;

import com.floyd.core.BaseTest;
import com.floyd.core.database.ConnectionProvider;
import com.floyd.core.database.DatabaseType;
import com.floyd.core.database.orm.support.TestEntities;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * @author floyd
 */
public class SqlSessionFactoryTest extends BaseTest {

    private static final long WORKER_SHIFT = 12L;
    private static final long DATACENTER_SHIFT = 17L;
    private static final long NODE_MASK = 0x1FL;

    @Test
    public void testSnowflakeNodeIds_ReachTheGeneratedKeys() throws SQLException {
        SqlSessionFactory factory = new SqlSessionFactory(provider(), 5L, 7L);
        TestEntities.Home home = new TestEntities.Home();
        home.setOwner(UUID.randomUUID());
        home.setWorld("world");

        try (SqlSession session = factory.openSession()) {
            session.insert(home);
        }

        long id = home.getId();
        assertEquals(5L, (id >> WORKER_SHIFT) & NODE_MASK);
        assertEquals(7L, (id >> DATACENTER_SHIFT) & NODE_MASK);
    }

    @Test
    public void testConstructor_RejectsOutOfRangeNodeIds() throws SQLException {
        ConnectionProvider provider = provider();

        assertThrows(IllegalArgumentException.class, () -> new SqlSessionFactory(provider, 32L, 0L));
        assertThrows(IllegalArgumentException.class, () -> new SqlSessionFactory(provider, 0L, 32L));
    }

    private static ConnectionProvider provider() throws SQLException {
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(connection.prepareStatement(anyString(), anyInt())).thenReturn(statement);
        when(connection.getAutoCommit()).thenReturn(true);
        when(statement.executeUpdate()).thenReturn(1);

        ConnectionProvider provider = mock(ConnectionProvider.class);
        when(provider.getType()).thenReturn(DatabaseType.MYSQL);
        when(provider.getConnection()).thenReturn(connection);
        return provider;
    }
}
