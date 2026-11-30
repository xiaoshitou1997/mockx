# 数据库迁移执行守则（MockX）

本文是 `mockx-service/src/main/resources/db/migration/` 下 Flyway 脚本的**执行安全说明**，与 `docs/HLD.md` 的持久层章节配套。条款依据 mv-coding-standards `schema-migrations`。

## 执行通道

| 环境 | migrate 执行方式 | 应用启动行为 |
|---|---|---|
| 开发/测试 | 随应用启动自动执行（`spring.flyway.enabled=true`，`baseline-on-migrate=true`） | 正常启动，`ddl-auto=update` |
| 生产 | 发布流水线步骤执行 | 仅 `validate`，不 migrate（`application-prod.yml`） |

生产环境（`prod` profile）的 `ddl-auto` 非 `validate` 时，`ProductionSchemaPolicyListener` 在环境就绪阶段（Hibernate 初始化之前）直接拒绝启动并输出原因。schema 的真相源是迁移脚本，不是 Hibernate。

## 脚本纪律

- 版本号全局单调递增整数（`V1__`、`V2__`…），不用时间戳式；同一版本全环境只提交一份。
- **脚本一经任一环境应用即不可修改**，修正以追加新脚本实现（改动已应用脚本会因校验和不一致使 `validate` 失败）。
- 已应用脚本的补充说明写在本文件与 HLD，不写回脚本注释（注释计入 Flyway 校验和）。
- 多方言项目的方言专属 SQL 按 `db/migration/{vendor}` 分目录；本项目仅支持 PostgreSQL，暂不分子目录。

## 存量脚本与其执行安全

| 脚本 | 变更 | 执行安全要点 |
|---|---|---|
| `V1__baseline.sql` | 基线建表 | 新库一次建成；已应用后不可改 |
| `V2__server_name_unique.sql` | ①按 `(workspace_id, name)` 去重改名 ②建唯一索引 `uk_servers_workspace_name` | 含**全表回填 + 建索引**，属需评估锁路径的变更，见下 |
| `V3__audit_actor_columns.sql` | 各表追加 `created_by` / `updated_by` | 列可空，加列本身为元数据级操作 |
| `V4__delete_mqtt_servers.sql` | 删除 MQTT 协议范围收敛后的存量资源（服务器/端点/场景/会话/计划/日志/附件/模板） | 启动期 ApplicationRunner 迁入脚本；按协议条件删除，幂等可重跑 |
| `V5__rename_constraints_and_indexes.sql` | 匿名 CHECK/唯一约束/索引改名为 `ck_{表}_{语义}`、`uk_{表}_{列}`、`idx_{表}_{列}` | 仅重命名，`pg_constraint`/`pg_class` 存在性守卫，事务内可安全重跑 |
| `V6__narrow_column_lengths.sql` | 列宽收敛到与后端校验同口径（如 `servers.name` 128、`users.role` 64） | 先按目标宽度统计超长行，**发现超长即报错**（不截断数据），再改类型 |
| `V7__add_check_constraints.sql` | 封闭值域 CHECK：端口区间、模板来源、消息角色 | `NOT VALID` 先加，再校验存量；存量不满足时保留 `NOT VALID` 并提示 |
| `V8__make_audit_timestamps_not_null.sql` | 审计列 `created_at`/`updated_at` 回填后置 `NOT NULL` | 先回填空值，再加已校验 CHECK，最后收紧约束，避免二次全表扫描 |
| `V9__add_user_role_foreign_key.sql` | `users.role` → `roles.name` 外键 | 先查孤儿角色；有孤儿时以 `NOT VALID` 加约束并提示清理 |
| `V10__add_query_indexes.sql` | 29 个热点查询谓词索引（`endpoints.server_id`、`scenes.endpoint_id` 等） | `CREATE INDEX IF NOT EXISTS`；大表可改 `CONCURRENTLY`（事务外执行，见下） |
| `V11__seed_permissions_and_roles.sql` | 权限树节点（域目录/页面/操作）与内置角色授予的幂等 upsert | 种子数据版本化；`on conflict do nothing/do update`，不写任何账号行 |
| `V12__add_permissions_audit_columns.sql` | ①`permissions` 补 `created_by`/`updated_by`（V3 遗漏，实体经 BaseEntity 已映射）②FK 名对齐 `fk_{表}_{引用表}`：`fk_role_permissions_permissions`/`fk_role_permissions_roles`/`fk_users_roles` | 加列可空、元数据级；约束改名有存在性守卫，事务内可安全重跑 |
| `V13__add_soft_delete_columns.sql` | 13 张无业务唯一键的实体表补 `deleted boolean not null default false`（Hibernate `@SoftDelete` 逻辑删除） | 加列带默认值，PG11+ 元数据级；带业务唯一键的表（servers/roles/users/api_keys/permissions）与 request_logs 保持物理删除——软删行会占住唯一键槽位、日志清理是硬删契约 |
| `V14__audit_columns_to_timestamptz.sql` | 全部 `created_at`/`updated_at` 与 `agent_run_operations.started_at/completed_at` 从 `timestamp(6)` 改 `timestamptz(6)`（Java 侧同步 `LocalDateTime`→`Instant`） | `USING ... at time zone current_setting('TimeZone')` 按 DB 会话时区解释历史墙钟值——**执行通道须保证 DB 会话时区与应用历史运行时区一致**（部署两侧同区固定）；全表重写，大表走维护窗口 |
| `V15__seed_builtin_templates.sql` | 11 个内置模板（27 端点、8 场景）版本化种子；`TemplateSeeder` ApplicationRunner 与 `classpath:templates/*.json` 资源删除 | `where not exists` 幂等守卫（按 name+SYSTEM 判存在），旧 runner 播过的行不覆盖；JSON 列与 JsonMapConverter 同构（紧凑、键排序） |
| `V16__diameter_avp_dictionary.sql` | Diameter AVP 字典落库（`diameter_avp_definitions` 表，56 条 RFC 基础种子）；`platform:diameter_dict:manage` 权限点及其授予退役 | 建表 `if not exists` + `on conflict do nothing` 幂等；字典从此只读（GET），运行时注册入口（POST）下线，新增定义追加新脚本 |

### V2 的锁路径评估

1. 去重回填是**单条集合式 UPDATE**（`row_number()` 窗口函数一次完成），不是逐行循环，避免 N 次单行更新。
2. 执行前应设锁等待超时，超时即失败重试，避免锁请求排队阻塞 `servers` 表：
   - PostgreSQL：`SET lock_timeout = '3s';`
   - 该设置由迁移执行通道负责，不写入迁移脚本（脚本应在任意通道下语义一致）。
3. 若 `servers` 已达千万行级，唯一索引改用两条口令，避免长时阻塞写入：
   ```sql
   CREATE UNIQUE INDEX CONCURRENTLY uk_servers_workspace_name ON servers (workspace_id, name);
   ALTER TABLE servers ADD CONSTRAINT uk_servers_workspace_name UNIQUE USING INDEX uk_servers_workspace_name;
   ```
   注意 `CONCURRENTLY` **必须在事务外执行**（Flyway 需关闭该脚本的事务），失败后会留下无效索引，须先 `DROP INDEX` 清理再重试。
4. 小表（当前项目规模）直接 `CREATE UNIQUE INDEX` 即可，无需 `CONCURRENTLY`。
5. 生产发布窗口不承担长 DDL：大表变更走维护窗口或在线工具，不在业务高峰直接执行。

## expand–contract

需要改列类型或收紧约束时，按 expand–contract 分步进行，每一步都能与在用版本共存：

1. 新增列（可空或带默认），新旧代码同时写；
2. 回填历史数据（按主键游标分批限速，不用单条大 UPDATE）；
3. 切换读取路径；
4. 旧列延迟到后续版本删除。

schema 不为「可反向 DDL 回滚」而设计，回滚靠向前修复。

## 种子数据

- **权限点与内置角色**（`V11`）：版本化种子数据，随代码发布（迁移脚本幂等 upsert），数据库是权限点的真相源；应用侧不再有 `RoleSeeder`，权限树结构（目录/页面/操作三层）由脚本定义；新增权限点一律**追加新脚本**（不修改已发布脚本，校验和不可变）。
- **内置模板**（`V15`）：11 个内置模板随迁移幂等播种（`where not exists` 按 name+SYSTEM 判存在，不覆盖已有行）；应用侧不再有 `TemplateSeeder`，`classpath:templates/*.json` 资源已删除。新增/修订内置模板一律追加新脚本。
- **Diameter AVP 字典**（`V16`）：RFC 基础集 56 条随迁移播种；字典表是唯一定义源，运行时只读（自定义 AVP 走场景内 `{code,type,value}` 显式声明透传，无需注册）；新增定义追加新脚本。`AvpDictionary` 改为启动期从库加载的只读实例，经构造注入进 `DiameterCodec`。
