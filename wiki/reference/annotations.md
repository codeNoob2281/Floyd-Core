# 注解速查

## 框架注解

### @SubCommandHandler

标记一个类为命令处理器，注册根命令。

```java
@SubCommandHandler(rootCommand = "backpack")
public class BackpackSubCmdHandler { }
```

| 属性 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `rootCommand` | `String` | 是 | 根命令名，必须在 `plugin.yml` 的 `commands` 中声明 |

- 目标：`TYPE`，可继承（`@Inherited`）
- 元注解：`@Component`（自动成为 Spring Bean）
- 同一 `rootCommand` 的多个类会被合并；路径冲突在启动期报错

### @SubCommandMapping

把一个方法映射到子命令路径。

```java
@SubCommandMapping(commands = {"clear", "confirm"}, permission = "myplugin.clear")
public boolean onConfirm(CommandSender sender) { ... }
```

| 属性 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `commands` | `String[]` | `{}` | 子命令路径；空数组 = 根命令本身 |
| `permission` | `String` | `""` | 执行所需权限，空串 = 不校验 |
| `isFallback` | `boolean` | `false` | 未匹配任何子命令时的兜底处理器 |

- 目标：`METHOD`
- 返回值：`void` / `boolean` / `SubCommandInvokeResult`
- 每个根命令只允许一个 `isFallback = true` 的方法

### @SubCommandParam

把第 N 个参数绑定到方法参数或 POJO 字段。

```java
@SubCommandParam(index = 0, description = "target player",
        completer = ParameterCompleterFactory.ONLINE_PLAYERS) Player target
```

| 属性 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `index` | `int` | 必填 | 参数下标（0 起），从子命令路径之后计数 |
| `description` | `String` | `""` | 错误提示中的参数名 |
| `required` | `boolean` | `true` | 缺失时是否报错 |
| `defaultValue` | `String` | `""` | 可选参数的默认值（会再做类型转换） |
| `completer` | `String` | `""` | 补全器的 Bean 名 |

- 目标：`PARAMETER`、`FIELD`

### @SubCommandBody

把多个参数绑定到一个 POJO，POJO 字段上用 `@SubCommandParam` 标注。

```java
@SubCommandMapping(commands = "admin")
public void admin(CommandSender sender, @SubCommandBody AdminBody body) { }
```

- 目标：`PARAMETER`
- POJO 需要无参构造器；字段可为 `private`

### @RequiredPermission

方法级权限校验，由 `PermissionAspect` 通过 AOP 拦截。

```java
@RequiredPermission(value = "floydbackpack.clear", message = "§c权限不足", tipPermValue = true)
public void clear(Player player) { }
```

| 属性 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `value` | `String` | 必填 | 权限节点，空串会抛 `PluginBizException` |
| `message` | `String` | `"you don't have permission to execute this command."` | 失败提示 |
| `tipPermValue` | `boolean` | `false` | 提示中是否带上权限节点 |

- 目标：`METHOD`
- 方法参数中必须有一个 `Player`
- 参数中含控制台发送者时直接放行

## ORM 注解

用于 `com.floyd.core.database.orm` 的 PO ↔ 表映射，各注解属性的完整说明见[数据库 · 注解配置](/modules/database/annotations)。

### @Table

标记可持久化实体并声明表名。

| 属性 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `value` | `String` | 是 | 表名，允许 `schema.table`（各段分别加引号） |

- 目标：`TYPE`

### @Id

标记主键字段，每个实体恰好一个。

| 属性 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `strategy` | `IdStrategy` | `AUTO` | 主键生成策略 |

- `IdStrategy`：`AUTO`（数据库自增）/ `INPUT`（调用方赋值）/ `UUID` / `ASSIGN_ID`
- 目标：`FIELD`

### @Column

自定义字段映射的列。

| 属性 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `value` | `String` | `""` | 列名，空 = 按蛇形命名策略 |
| `ignore` | `boolean` | `false` | 不持久化该字段 |
| `insertable` | `boolean` | `true` | 是否参与 `INSERT` |
| `updatable` | `boolean` | `true` | 是否参与 `UPDATE` |

- 目标：`FIELD`

### @Version

标记乐观锁列，`UPDATE` 追加 `AND version = ?` 并把版本列 +1。

- 字段只能是 `long` / `Long` / `int` / `Integer`，不能与 `@Id` 同字段；初始值由调用方写入（通常 1）
- `upsert` 对带 `@Version` 的实体拒绝
- 目标：`FIELD`

### @Enumerated

声明枚举字段的存储方式。

| 属性 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `value` | `EnumType` | `NAME` | `NAME`（存 `name()`）或 `ORDINAL`（存序号） |

- 目标：`FIELD`

### @Convert

用 `ValueConverter` 在入库前转换字段值、读取时转回。

| 属性 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `value` | `Class<? extends ValueConverter<?, ?>>` | 是 | 转换器类，需公共无参构造器 |

- 目标：`FIELD`

## 配合使用的 Spring 注解

| 注解 | 用途 |
| --- | --- |
| `@Component` / `@Service` | 让类成为 Bean（命令处理器、配置项、消息、补全器都必须） |
| `@ComponentScan(basePackages = {...})` | 同时扫描插件包与 `com.floyd.core` |
| `@Configuration` + `@Bean` | 手工装配无法自动构造的对象 |
| `@Autowired` + `@Lazy` | 字段注入、断开循环依赖 |
| `@Order` | 调整 `TypeConvertProvider` 等的注册顺序 |

## 校验时机

| 校验 | 时机 |
| --- | --- |
| 根命令为空 | 启动期 |
| 参数类型不支持 | 启动期（`ParameterResolver`） |
| 路径重复 | 启动期（合并映射表） |
| 多个 fallback | 启动期 |
| 权限不足 | 运行期（命令分发前 / 切面拦截） |
| 参数缺失、类型转换失败 | 运行期（发红色提示，不执行方法） |
