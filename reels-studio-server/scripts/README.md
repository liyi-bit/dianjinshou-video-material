# scripts/ · 后端运维脚本

这里放**不是业务代码**但有复用价值的运维/测试工具。每个脚本自成一体,用 `node` 直跑。

## 前置依赖

所有脚本共享两个外部依赖:

| 依赖 | 位置 | 用途 |
|---|---|---|
| `pg` node 客户端 | `qa/db-probes/node_modules/pg` | 数据库 JDBC-equivalent 客户端 |
| 数据源配置 | `reels-studio-server/src/main/resources/application-local.yml` | 连接串 / 凭据 |

**为什么复用 qa 的 pg?** 避免在 server 里重复引 `package.json` + `node_modules`。这俩目录都在同一个 repo,脚本用相对路径解析,不跨仓库。

如果 `qa/db-probes/node_modules/pg` 不存在,先:
```
cd qa/db-probes
npm install
```

## 脚本清单

### `backup-db.mjs` · 全量数据备份

```
cd reels-studio-server
node scripts/backup-db.mjs
```

**产出**:`reels-studio-server/target/db-backup-{yyyyMMddHHmmss}/`
- `_flyway.json` · Flyway 迁移历史
- `_sequences.json` · 所有 BIGSERIAL 序列的 `last_value` + `is_called`
- `_meta.json` · 行数统计 + 时间戳
- `{table}.json` · 每张业务表一份 JSON 数组
- 同时写 `target/db-backup-latest.json` 指针供 `restore-db.mjs` 直读

**什么时候用**:
- 用户要重配置 / 迁移 DB
- 跑高危 SQL 前留底
- 每日快照(可手动或 cron)

**备份的是什么**:
- 所有业务表的**数据行**(包括 `is_deleted=TRUE` 的软删行,真实状态)
- **不包括 DDL**(DDL 在 Flyway `V*.sql` 里,靠 git 保留)

---

### `restore-db.mjs` · 从备份恢复数据

```
cd reels-studio-server

# dry run:只打印计划,不写库
node scripts/restore-db.mjs

# 真实恢复:必须显式 CONFIRM=1
CONFIRM=1 node scripts/restore-db.mjs

# 指定其他备份目录(默认读 target/db-backup-latest.json)
CONFIRM=1 node scripts/restore-db.mjs target/db-backup-20260410114340
```

**前置**:目标 DB 的 Flyway 必须**至少到 v5**(即 schema 已就绪)。如果是空库:
```
./mvnw spring-boot:run   # 让 Flyway 跑完 V1~V5 建 schema
# 启动完立刻停掉 JVM
```

**恢复流程**:
1. 校验 `flyway_schema_history` ≥ v5 → 不够则 exit 2
2. `BEGIN` + `SET CONSTRAINTS ALL DEFERRED`
3. 按外键依赖**倒序** `TRUNCATE ... RESTART IDENTITY CASCADE`
4. 按依赖**正序** `INSERT`,**保持原 id**
5. `setval` 重置所有序列到备份时的 `last_value` + `is_called`
6. `COMMIT`
7. 行数校验 expect vs actual,不一致 exit 4

**事务安全**:整个过程在单事务内,任何一步失败都 `ROLLBACK`,不会留半态数据。

---

### `cleanup-test-data.mjs` · 测试数据清场

```
cd reels-studio-server
node scripts/cleanup-test-data.mjs
```

**用途**:把 curl 自测 / QA 冒烟期间创建的残留行清掉,留下**干净的种子状态**:
- `LIB-SEED0001` 素材库
- `FD-SEED0001` / `FD-SEED0002` 文件夹
- `AST-2026-04-00001/00002/00003` 素材

**清理动作**(不是真删,是 `is_deleted=TRUE` 软删,便于回滚):
- 非种子 `library` / `folder` / `asset` → `is_deleted=TRUE`
- 种子行 → `is_deleted=FALSE`(若误删则恢复)
- 孤儿 `ai_parse_task`(指向已软删 asset 的) → **物理删除**(它不支持软删)

**什么时候用**:
- 跑完 `target/m1-007-curl.mjs` / `m1-008-curl.mjs` 后回归前
- `stats` 类断言因残留数据失败时
- 新会话开场,希望 DB 回到「干净 seed」基线

---

## 典型场景

### 场景 A · 重配置 DB(最关键)

```bash
# 1. 当前 JVM kill
taskkill /PID <8080-pid> /F

# 2. 备份现有数据
cd reels-studio-server
node scripts/backup-db.mjs
# → 生成 target/db-backup-{ts}/,100 行 13 表

# 3. 用户完成 DB 重配置

# 4. 启动一次 Boot 让 Flyway 在新 DB 建 schema
./mvnw spring-boot:run
# 等到 "Successfully applied 5 migrations" + "Started Reels" 后 Ctrl-C

# 5. 恢复数据(CONFIRM=1 真实写入)
CONFIRM=1 node scripts/restore-db.mjs

# 6. 重启 Boot
./mvnw spring-boot:run
```

### 场景 B · 跑完自测想重置

```bash
cd reels-studio-server
node scripts/cleanup-test-data.mjs
# 然后再跑 curl / QA 冒烟
```

### 场景 C · 不确定 DB 状态,先备一份再说

```bash
node scripts/backup-db.mjs
# 任意时间点都可以,越多越好,体积几百 KB 不占地方
```

## 注意事项

- **target/ 是 gitignored**,所以 backup 产出不进版本库(这是故意的,避免 DB 快照污染 git)
- **ai_parse_task 是物理删**(其它表走软删),因为它没有 `is_deleted` 列
- **新会话别忘先备份再动 DB**,`target/db-backup-latest.json` 指向上次最新备份可作最后防线
- Windows 上 `ffmpeg` / `psql` 没安装也没关系,这些脚本只需 `node` 和复用的 `pg` 包
