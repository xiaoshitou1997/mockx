# 数据库迁移执行守则（MockX）

本文是 `mockx-service/src/main/resources/db/migration/` 下 Flyway 脚本的**执行安全说明**，与 `docs/HLD.md` 的持久层章节配套。条款依据 mv-coding-standards `schema-migrations`。

## 执行通道

| 环境 | migrate 执行方式 | 应用启动行为 |
|---|---|---|
| 开发/测试 | 随应用启动自动执行（`spring.flyway.enabled=true`，`baseline-on-migrate=true`） | 正常启动，`ddl-auto=update` |
| 生产 | 发布流水线步骤执行 | 仅 `validate`，不 migrate（`application-prod.yml`） |

生产环境的 `ddl-auto` 非 `validate` 时，`ProductionSchemaGuard` 会在启动完成后拒绝启动并输出原因。schema 的真相源是迁移脚本，不是 Hibernate。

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

角色与模板种子由应用启动期的 Seeder 写入（`RoleSeeder`、`TemplateSeeder`），不走迁移脚本。这是已记录的偏离：种子内容随业务代码演进而非 schema 演进，放在应用侧便于校验业务规则；代价是数据库层无种子版本记录。
