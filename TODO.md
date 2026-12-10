# TODO

ORM 分期计划。P0–P5 已完成（`src/main/java/com/floyd/core/database/orm`），下面只记录未做的部分。

## P6 — 装配与仓储层

- [ ] `BaseRepository<T, ID>` / `AbstractRepository<T, ID>`：`findById`、`findAll`、`save`、`count`、`deleteById`
- [ ] 分页 `Page<T>` / `Pageable`：`LIMIT ? OFFSET ?` + `COUNT(1)` 两条语句
- [ ] `FloydOrmConfiguration`：装配 `ConnectionProvider`、`SqlDialect`、`TypeHandlerRegistry`、`SqlSessionFactory`、`TransactionTemplate`
- [ ] 启动扫描插件包下的 `@Table` 预热元数据；可选与 `Show.columns` 比对做 schema 校验（只告警，不阻断启动）
- [ ] `FloydPlugin#onDisable` 调用 `EntityMetaRegistry#clear()`，避免热重载时元数据强引用插件类导致类泄漏

## P7 — 进阶特性

- [ ] 乐观锁 `@Version`：`UPDATE ... SET version = version + 1 WHERE id = ? AND version = ?`，影响 0 行时抛 `OptimisticLockException`
- [ ] 审计字段 `@CreatedAt` / `@UpdatedAt`，由会话用可注入的 `Clock` 填充
- [ ] 异步执行器 `OrmExecutor`：`CompletableFuture` 封装，避免在 Bukkit 主线程阻塞；SQLite 写操作串行化
- [ ] 可选 `@Transactional`（AOP），复用现有 ThreadLocal 事务上下文
- [ ] 可选逻辑删除 `@LogicDelete`

## P8 — 文档与发布

- [ ] `wiki/modules/orm.md` 与 `wiki/en/modules/orm.md`
- [ ] `wiki/reference/annotations.md` 补充 ORM 注解
- [ ] `CHANGELOG.md` 汇总本分支提交
- [ ] 评估用 ORM 重写 `Backup` 的逐行导入（需确认是否动旧 API）

## 已知边界

- 条件参数经 `TypeHandler#toParameter` 转换，但 `Condition#raw` 的参数原样绑定
- `batchInsert` 不回填自增主键；自动提交模式下自动包一层事务
- 不做关联映射（`@OneToMany` 等），join 用 `RowMapper` 手写投影
- SQLite 无 `getGeneratedKeys`，主键走 `RETURNING`；单语句参数上限 999
