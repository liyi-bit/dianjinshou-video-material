#!/usr/bin/env node
// DB 全量数据备份(不含 DDL,DDL 在 Flyway V*.sql 里)
//
// 用法:
//   cd reels-studio-server
//   node scripts/backup-db.mjs
//
// 输出:
//   reels-studio-server/target/db-backup-{yyyyMMdd-HHmmss}/
//     _flyway.json       迁移历史(5 条起步)
//     _sequences.json    所有 BIGSERIAL 序列的 last_value + is_called
//     _meta.json         表 → 行数统计 + 时间戳
//     {table}.json       每张业务表一份(JSON 数组)
//
//   reels-studio-server/target/db-backup-latest.json  指针(恢复脚本读)
//
// 依赖:
//   - Node 20+(原生 fetch / import.meta)
//   - qa/db-probes/node_modules/pg(复用已装的 pg 包,无需在 scripts 里再装)
//   - reels-studio-server/src/main/resources/application-local.yml(数据源)

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, '../..');
const serverRoot = path.resolve(__dirname, '..');
const pgPath = path.join(repoRoot, 'qa/db-probes/node_modules/pg');
const localYml = path.join(serverRoot, 'src/main/resources/application-local.yml');

if (!fs.existsSync(pgPath)) {
  console.error('❌ 未找到 pg 模块:', pgPath);
  console.error('   请先到 qa/db-probes 目录执行 npm install');
  process.exit(1);
}
if (!fs.existsSync(localYml)) {
  console.error('❌ 未找到 application-local.yml:', localYml);
  process.exit(1);
}

const require = createRequire(path.join(repoRoot, 'qa/db-probes/node_modules/.package/'));
const pg = require(pgPath);

// ---------- 解析数据源 ----------
const raw = fs.readFileSync(localYml, 'utf8');
const grab = (k) => raw.match(new RegExp('^\\s*' + k + ':\\s*(.+?)\\s*$', 'm'))?.[1]?.replace(/^['"]|['"]$/g, '');
const dsUrl = grab('url');
const m = dsUrl.match(/jdbc:postgresql:\/\/([^:/]+)(?::(\d+))?\/(.+?)(?:\?|$)/);
const cfg = { host: m[1], port: +(m[2] || 5432), database: m[3], user: grab('username'), password: grab('password') };

// ---------- 业务表按外键依赖顺序 ----------
const TABLES = [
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

// ---------- 输出目录 ----------
const ts = new Date().toISOString().replace(/[-:T]/g, '').slice(0, 14); // yyyyMMddHHmmss
const outDir = path.join(serverRoot, 'target', 'db-backup-' + ts);
fs.mkdirSync(outDir, { recursive: true });

// ---------- 开始备份 ----------
const client = new pg.Client(cfg);
await client.connect();

console.log('=== DB 备份 ===');
console.log('目标:', cfg.host + ':' + cfg.port + '/' + cfg.database);
console.log('输出:', outDir);
console.log();

const summary = { timestamp: ts, db: cfg.database, host: cfg.host, tables: {} };

// Flyway 状态
const fw = await client.query('SELECT * FROM flyway_schema_history ORDER BY installed_rank');
fs.writeFileSync(path.join(outDir, '_flyway.json'), JSON.stringify(fw.rows, null, 2));
console.log('[flyway] 已备份', fw.rows.length, '条迁移记录');
console.log('  最新版本:', fw.rows.at(-1)?.version, '-', fw.rows.at(-1)?.description);

// 每张业务表
for (const t of TABLES) {
  const exists = await client.query('SELECT to_regclass($1) AS reg', ['public.' + t]);
  if (!exists.rows[0].reg) {
    console.log('[' + t + '] 表不存在,跳过');
    summary.tables[t] = { exists: false };
    continue;
  }
  const r = await client.query(`SELECT * FROM "${t}"`);
  fs.writeFileSync(path.join(outDir, t + '.json'), JSON.stringify(r.rows, null, 2));
  summary.tables[t] = { exists: true, rows: r.rows.length };
  console.log('[' + t + '] 备份', r.rows.length, '行');
}

// 所有序列 last_value
console.log();
console.log('=== 序列值 ===');
const seqRes = await client.query(`
  SELECT sequence_schema, sequence_name
  FROM information_schema.sequences
  WHERE sequence_schema = 'public'
  ORDER BY sequence_name
`);
const sequences = {};
for (const row of seqRes.rows) {
  const name = row.sequence_name;
  const s = await client.query(`SELECT last_value, is_called FROM "${name}"`);
  sequences[name] = { last_value: String(s.rows[0].last_value), is_called: s.rows[0].is_called };
  console.log('  ' + name.padEnd(40), 'last_value=' + s.rows[0].last_value, 'is_called=' + s.rows[0].is_called);
}
fs.writeFileSync(path.join(outDir, '_sequences.json'), JSON.stringify(sequences, null, 2));

fs.writeFileSync(path.join(outDir, '_meta.json'), JSON.stringify(summary, null, 2));

await client.end();

console.log();
console.log('=== 备份完成 ===');
console.log('目录:', outDir);
const totalRows = Object.values(summary.tables).reduce((s, t) => s + (t.rows || 0), 0);
console.log('总行数:', totalRows, '  总表数:', Object.values(summary.tables).filter(t => t.exists).length);

// latest 指针(供 restore-db 直读)
const latestPtr = path.join(serverRoot, 'target', 'db-backup-latest.json');
fs.writeFileSync(latestPtr, JSON.stringify({ latestDir: outDir, timestamp: ts }, null, 2));
console.log('latest 指针:', latestPtr);
