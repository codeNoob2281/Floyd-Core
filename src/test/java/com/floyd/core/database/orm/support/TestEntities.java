package com.floyd.core.database.orm.support;

import com.floyd.core.database.orm.annotation.Id;
import com.floyd.core.database.orm.annotation.IdStrategy;
import com.floyd.core.database.orm.annotation.Table;
import com.floyd.core.database.orm.annotation.Version;

import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Entities shared by the ORM tests.
 *
 * @author floyd
 */
public final class TestEntities {

    private TestEntities() {
    }

    /**
     * Auto increment primary key, the common shape.
     */
    @Table("player_backpack")
    public static class Backpack {

        @Id
        private Long id;
        private UUID owner;
        private String name;
        private int level;
        private boolean locked;
        private Instant createdAt;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public UUID getOwner() {
            return owner;
        }

        public void setOwner(UUID owner) {
            this.owner = owner;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public int getLevel() {
            return level;
        }

        public void setLevel(int level) {
            this.level = level;
        }

        public boolean isLocked() {
            return locked;
        }

        public void setLocked(boolean locked) {
            this.locked = locked;
        }

        public Instant getCreatedAt() {
            return createdAt;
        }

        public void setCreatedAt(Instant createdAt) {
            this.createdAt = createdAt;
        }
    }

    /**
     * Snowflake primary key assigned by the ORM before the insert.
     */
    @Table("player_home")
    public static class Home {

        @Id(strategy = IdStrategy.ASSIGN_ID)
        private Long id;
        private UUID owner;
        private String world;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public UUID getOwner() {
            return owner;
        }

        public void setOwner(UUID owner) {
            this.owner = owner;
        }

        public String getWorld() {
            return world;
        }

        public void setWorld(String world) {
            this.world = world;
        }
    }

    /**
     * UUID primary key assigned by the ORM before the insert.
     */
    @Table("player_token")
    public static class Token {

        @Id(strategy = IdStrategy.UUID)
        private UUID id;
        private String value;

        public UUID getId() {
            return id;
        }

        public void setId(UUID id) {
            this.id = id;
        }

        public String getValue() {
            return value;
        }

        public void setValue(String value) {
            this.value = value;
        }
    }

    /**
     * Table whose only column is the generated key.
     */
    @Table("empty_row")
    public static class EmptyRow {

        @Id
        private Long id;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }
    }

    /**
     * Caller assigned primary key, the ORM must never generate it.
     */
    @Table("manual_row")
    public static class ManualRow {

        @Id(strategy = IdStrategy.INPUT)
        private String id;
        private String name;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }

    /**
     * Enum column, stored by name.
     */
    @Table("state_row")
    public static class StateRow {

        @Id
        private Long id;
        private Switch state;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public Switch getState() {
            return state;
        }

        public void setState(Switch state) {
            this.state = state;
        }
    }

    /**
     * Enum used by {@link StateRow}.
     */
    public enum Switch {
        ON, OFF
    }

    /**
     * Caller assigned primary key plus an optimistic locking column.
     */
    @Table("versioned_row")
    public static class VersionedRow {

        @Id(strategy = IdStrategy.INPUT)
        private String id;
        private String name;
        @Version
        private long version;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public long getVersion() {
            return version;
        }

        public void setVersion(long version) {
            this.version = version;
        }
    }

    /**
     * Caller assigned primary key plus a nullable wrapper version, used to test the null and int
     * overflow handling of the optimistic lock.
     */
    @Table("wrapper_version_row")
    public static class WrapperVersionRow {

        @Id(strategy = IdStrategy.INPUT)
        private String id;
        private String name;
        @Version
        private Integer version;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public Integer getVersion() {
            return version;
        }

        public void setVersion(Integer version) {
            this.version = version;
        }
    }

    /**
     * Entity using a legacy {@link Date} field.
     */
    @Table("dated_row")
    public static class DatedRow {

        @Id
        private Long id;
        private Date happenedAt;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public Date getHappenedAt() {
            return happenedAt;
        }

        public void setHappenedAt(Date happenedAt) {
            this.happenedAt = happenedAt;
        }
    }
}
