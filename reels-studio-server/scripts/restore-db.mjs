#!/usr/bin/env node
// DB 恢复 —— 配合 scripts/backup-db.mjs 产出的备份目录
//
// 用法:
//   1. 用户完成 DB 重配置 + application-local.yml 连接信息 OK
//   2. 启动一次 Spring Boot(./mvnw spring-boot:run)让 Flyway 跑完 V1~V5 迁移
//   3. 停掉 Spring Boot
//   4. cd reels-studio-server
//      CONFIRM=1 node scripts/restore-db.mjs [backup-dir]
//      不指定 backup-dir 则读 target/db-backup-latest.json
//
// 不设 CONFIRM=1 时只打印将要做的事,不真实写库(dry-run)。
//
// 恢复流程:
//   - 校验 Flyway 状态(至少 v5,不够则拒绝)
//   - 按外键依赖倒序 TRUNCATE ... RESTART IDENTITY CASCADE
//   - 按依赖正序 INSERT 备份行,保持原 id
//   - setval 重置序列到备份时的 last_value
//   - 校验行数与备份一致

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, '../..');
const serverRoot = path.resolve(__dirname, '..');
const pgPath = path.join(repoRoot, 'qa/db-probes/node_modules/pg');
const localYml = path.join(serverRoot, 'src/main/resources/application-local.yml');

const require = createRequire(path.join(repoRoot, 'qa/db-probes/node_modules/.package/'));
const pg = require(pgPath);

// ---------- 定位备份目录 ----------
let backupDir = process.argv[2];
if (!backupDir) {
  const ptrPath = path.join(serverRoot, 'target', 'db-backup-latest.json');
  if (!fs.existsSync(ptrPath)) {
    console.error('❌ 未指定备份目录且找不到 target/db-backup-latest.json');
    console.error('   用法: node scripts/restore-db.mjs [backup-dir]');
    process.exit(1);
  }
  backupDir = JSON.parse(fs.readFileSync(ptrPath, 'utf8')).latestDir;
}
if (!fs.existsSync(backupDir)) {
  console.error('❌ 备份目录不存在:', backupDir);
  process.exit(1);
}
console.log('=== DB 恢复 ===');
console.log('备份源:', backupDir);

// ---------- 解析数据源 ----------
const raw = fs.readFileSync(localYml, 'utf8');
const grab = (k) => raw.match(new RegExp('^\\s*' + k + ':\\s*(.+?)\\s*$', 'm'))?.[1]?.replace(/^['"]|['"]$/g, '');
const dsUrl = grab('url');
const m = dsUrl.match(/jdbc:postgresql:\/\/([^:/]+)(?::(\d+))?\/(.+?)(?:\?|$)/);
const cfg = { host: m[1], port: +(m[2] || 5432), database: m[3], user: grab('username'), password: grab('password') };
console.log('目标 DB:', cfg.host + ':' + cfg.port + '/' + cfg.database);

const client = new pg.Client(cfg);
await client.connect();

// ---------- 依赖顺序 ----------
const INSERT_ORDER = [
  'user_account',
  'organization',
  'workspace',
  'user_workspace_role',
  'role_permission',
  'library',
  'folder',
  'asset',
  'asset_folder_rels',
  'asset_phashes',
  'tag_library',
  'tag_preset',
  'ai_parse_task',
];
const TRUNCATE_ORDER = [...INSERT_ORDER].reverse();

// ---------- 校验 Flyway 状态 ----------
try {
  const fw = await client.query('SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank');
  console.log('\n[flyway 校验]');
  for (const r of fw.rows) {
    console.log('  v' + String(r.version).padEnd(3), r.success ? '✓' : '✗', r.description);
  }
  const latest = fw.rows.at(-1);
  if (!latest || Number(latest.version) < 5) {
    console.error('\n❌ 新 DB 的 Flyway 版本低于 v5,请先启动一次 Spring Boot 让迁移跑完');
    console.error('   当前最新版本:', latest?.version ?? '无');
    process.exit(2);
  }
  console.log('  → 最新 v' + latest.version + ',可继续恢复');
} catch (e) {
  console.error('\n❌ flyway_schema_history 表查询失败:', e.message);
  console.error('   请先启动一次 Spring Boot 让 Flyway 迁移建表');
  process.exit(2);
}

// ---------- 确认交互 ----------
if (process.env.CONFIRM !== '1') {
  console.log('\n⚠️  DRY RUN:即将 TRUNCATE 上述所有业务表并从备份重插。');
  console.log('   如确认继续,请设 CONFIRM=1:');
  console.log('     CONFIRM=1 node scripts/restore-db.mjs');
  await client.end();
  process.exit(0);
}

// ---------- 开始恢复 ----------
await client.query('BEGIN');
try {
  console.log('\n[truncate]');
  await client.query('SET CONSTRAINTS ALL DEFERRED');
  for (const t of TRUNCATE_ORDER) {
    try {
      await client.query(`TRUNCATE TABLE "${t}" RESTART IDENTITY CASCADE`);
      console.log('  ' + t);
    } catch (e) {
      console.log('  ' + t + ' 跳过(表不存在):', e.message);
    }
  }

  console.log('\n[insert]');
  for (const t of INSERT_ORDER) {
    const file = path.join(backupDir, t + '.json');
    if (!fs.existsSync(file)) {
      console.log('  ' + t + ' 跳过(备份文件缺失)');
      continue;
    }
    const rows = JSON.parse(fs.readFileSync(file, 'utf8'));
    if (rows.length === 0) {
      console.log('  ' + t + ' 0 行');
      continue;
    }
    const cols = Object.keys(rows[0]);
    const colList = cols.map(c => `"${c}"`).join(',');
    for (const row of rows) {
      const placeholders = cols.map((_, i) => '$' + (i + 1)).join(',');
      const values = cols.map(c => row[c]);
      await client.query(
        `INSERT INTO "${t}" (${colList}) VALUES (${placeholders})`,
        values
      );
    }
    console.log('  ' + t + ' ' + rows.length + ' 行');
  }

  console.log('\n[sequences]');
  const seqFile = path.join(backupDir, '_sequences.json');
  if (fs.existsSync(seqFile)) {
    const sequences = JSON.parse(fs.readFileSync(seqFile, 'utf8'));
    for (const [name, s] of Object.entries(sequences)) {
      await client.query(`SELECT setval($1, $2::BIGINT, $3)`, [name, s.last_value, s.is_called]);
      console.log('  ' + name.padEnd(40) + ' = ' + s.last_value + ' (is_called=' + s.is_called + ')');
    }
  }

  await client.query('COMMIT');
  console.log('\n[commit] ✓');
} catch (e) {
  await client.query('ROLLBACK');
  console.error('\n❌ 恢复失败已回滚:', e.message);
  console.error(e.stack);
  process.exit(3);
}

// ---------- 行数校验 ----------
console.log('\n[verify]');
let allMatch = true;
for (const t of INSERT_ORDER) {
  const file = path.join(backupDir, t + '.json');
  if (!fs.existsSync(file)) continue;
  const expect = JSON.parse(fs.readFileSync(file, 'utf8')).length;
  const actual = (await client.query(`SELECT COUNT(*)::int AS c FROM "${t}"`)).rows[0].c;
  const ok = expect === actual;
  if (!ok) allMatch = false;
  console.log('  ' + (ok ? '✓' : '✗') + ' ' + t.padEnd(24) + ' expect=' + expect + ' actual=' + actual);
}

await client.end();
console.log();
console.log(allMatch ? '=== ✅ 恢复完成,行数校验通过 ===' : '=== ⚠️  行数不一致,请检查 ===');
process.exit(allMatch ? 0 : 4);
