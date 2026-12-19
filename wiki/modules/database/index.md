# 数据库

数据库模块为插件提供数据持久化能力，分为四部分：**连接与配置**（`DatabaseManager` / `@EnableDatabase`）、**SQL 构建器**（`Create` / `Select` / `Insert` / `Update` / `Delete` / `Show` / `Alter`）、**ORM**（`SqlSessionFactory` / `SqlSession` / `TransactionTemplate`）和 **注解配置**（实体与字段注解）。

| 子文档 | 内容 |
| --- | --- |
| [连接与配置](/modules/database/connection) | 支持的数据库、连接池初始化与 JDBC 参数、连接管理、`@EnableDatabase` 自动装配 |
| [SQL 构建器](/modules/database/sql-builder) | 字段类型、建表、查询、插入、更新与删除、结构查询与变更、CSV 备份、注意事项 |
| [ORM 映射与读写](/modules/database/orm) | 实体映射、主键策略、内置字段类型、CRUD、条件与排序、事务、乐观锁 `@Version` |
| [注解配置](/modules/database/annotations) | `@Table` / `@Id` / `@Column` / `@Version` / `@Enumerated` / `@Convert` / `@EnableDatabase` 各注解的属性、默认值、行为与校验规则 |
