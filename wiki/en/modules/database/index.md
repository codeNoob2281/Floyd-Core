# Database

The database module gives plugins data persistence in three parts: **Connection and Configuration** (`DatabaseManager` / `@EnableDatabase`), the **SQL Builders** (`Create` / `Select` / `Insert` / `Update` / `Delete` / `Show` / `Alter`) and the **ORM** (`SqlSessionFactory` / `SqlSession` / `TransactionTemplate`).

| Page | Covers |
| --- | --- |
| [Connection and Configuration](/en/modules/database/connection) | Supported databases, pool initialization and JDBC properties, connection management, `@EnableDatabase` auto-configuration |
| [SQL Builders](/en/modules/database/sql-builder) | Field types, creating tables, querying, inserting, updating and deleting, schema inspection and changes, CSV backup, caveats |
| [ORM Mapping and CRUD](/en/modules/database/orm) | Entity mapping, primary key strategies, built-in field types, CRUD, conditions and sorting, transactions, optimistic locking (`@Version`) |
