# TODO

ORM 分期计划。P0–P5 已完成，本轮补齐「部分更新 + 冲突忽略」。下面只记录仍未做的部分。

## 已具备

- 注解映射（`@Table` / `@Column` / `@Id` / `@Enumerated` / `@Convert`）、元数据缓存、`VarHandle` 字段访问
- 类型处理器（字符串/数值/布尔/时间/UUID/字节/枚举/自定义转换），保留 SQL `NULL` 语义
- 方法引用条件与排序、纯函数 SQL 生成、三种方言（MySQL / PostgreSQL / SQLite）
- 会话、事务（线程绑定、嵌套 savepoint）、批量插入（自动包事务，失败整批回滚）
- 主键：`AUTO` / `INPUT` / `UUID` / `ASSIGN_ID`
- 写入：`insert`、`insertIgnore`（冲突跳过）、`upsert`（冲突更新）、`updateById`（全列）、`updateSelective`（仅非 null）

## P6 — 装配、DDL 与元数据自省

- [ ] `BaseRepository<T, ID>` / `AbstractRepository<T, ID>`：`findById`、`findAll`、`save`、`count`、`deleteById`
- [ ] 分页 `Page<T>` / `Pageable`：`LIMIT ? OFFSET ?` + `COUNT(1)`
- [x] `FloydOrmConfiguration` / `@EnableDatabase`：`@EnableDatabase` 让 `FloydPlugin` 注册 `DatabaseConfiguration`，在同一配置类内创建 `DatabaseManager`（框架自带 `database.*` 配置）并声明 `SqlDialect`、`TypeHandlerRegistry`、`EntityMetaRegistry`、`SqlSessionFactory`、`TransactionTemplate`（可用 `OrmOptions` 覆盖 id 生成器、雪花节点与批大小，插件可用同名 Bean 覆盖任一装配项）
- [ ] 由 `@Table` 反推建表语句，复用 `Create` / `Column` 语义：主键、自增、非空、唯一、组合唯一、默认值
- [ ] 幂等加列 / 删列，复用 `Alter` 的「先查列是否存在」逻辑
- [ ] schema 校验：`Show.show().columns()` 与 `EntityMeta` 比对，缺列或类型不符只告警、不阻断启动
- [ ] `Show.show().tables()` 封装为诊断能力
- [ ] `FloydPlugin#onDisable` 调用 `EntityMetaRegistry#clear()`，避免热重载类泄漏

## P7 — 查询与写入能力补齐

- [ ] `insert` 返回非主键列（库端 `DEFAULT` 生成值回填），对应 syntax 的 `Insert.returning(Field...)`
- [ ] 动态插入列集合（稀疏写入），对应 `Insert.values(Field...)`
- [ ] 无 PO 查询：`selectRows(table, columns, condition)` 返回 `List<Map<String, Object>>`，供管理命令/统计使用
- [ ] 列投影查询，避免总是 `SELECT` 全部列
- [ ] 乐观锁 `@Version`：影响 0 行抛 `OptimisticLockException`
- [ ] 审计字段 `@CreatedAt` / `@UpdatedAt`，由可注入的 `Clock` 填充
- [ ] 异步执行器 `OrmExecutor`：`CompletableFuture` 封装，避免阻塞 Bukkit 主线程；SQLite 写操作串行化
- [ ] 可选 `@Transactional`（AOP），复用现有 ThreadLocal 事务上下文
- [ ] 可选逻辑删除 `@LogicDelete`

## P8 — 文档与迁移

- [x] `wiki/modules/database/orm.md` 与 `wiki/en/modules/database/orm.md`
- [ ] `wiki/reference/annotations.md` 补充 ORM 注解
- [ ] `CHANGELOG.md` 汇总本分支提交
- [ ] 用 `batchInsert` 重写 `Backup.importCsv` 的逐行导入（需确认是否动旧 API）
- [ ] CSV 导出/导入的跨库迁移能力评估（依赖 `Field#getUnifyTypeStr`）

## 明确不做

- 动态表名 / 分库分表：MC 服务器生态的数据量未到该规模，`@Table` 保持静态
- 关联映射（`@OneToMany` 等）：需要 join 时用 `RowMapper` 手写投影
- 无条件 `DELETE`：`SqlSession#delete` 继续拒绝空条件，`Condition#notIn` 拒绝空集合（否则渲染成恒真）

## 已知边界

- `updateSelective` 以 `null` 判断列是否写入，基本类型（`int` / `boolean`）永远写入；需要「不更新」时改用包装类型
- `insertIgnore` 不回填自增主键（MySQL 冲突时返回 0），实体保持 `null` id；只吞唯一键冲突，非空违约、超长、类型转换等错误在三种数据库上都会照常抛出
- 条件参数经 `TypeHandler#toParameter` 转换，但 `Condition#raw` 的参数原样绑定
- `batchInsert` 不回填自增主键；自动提交模式下自动包一层事务，运行时异常同样整体回滚；驱动返回 `SUCCESS_NO_INFO` 时按每条一行计数
- SQLite 无 `getGeneratedKeys`，主键走 `RETURNING`；单语句参数上限 999
- 方言在 `SqlSessionFactory` 构造时固定，切换数据库需重建 factory
