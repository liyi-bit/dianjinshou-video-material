#!/usr/bin/env node
// 测试数据清理 —— 把非种子数据软删,恢复 seed 行(curl 自测跑完后清场用)
//
// 保留:
//   LIB-SEED0001                              素材库种子
//   FD-SEED0001 / FD-SEED0002                  文件夹种子
//   AST-2026-04-00001/00002/00003              素材种子
//
// 清理:
//   非种子 library / folder / asset            置 is_deleted=TRUE
//   孤儿 ai_parse_task(指向已 is_deleted 的 asset) 物理删除
//
// 用法:
//   cd reels-studio-server
//   node scripts/cleanup-test-data.mjs
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, '../..');
const serverRoot = path.resolve(__dirname, '..');

const require = createRequire(path.join(repoRoot, 'qa/db-probes/node_modules/.package/'));
const pg = require(path.join(repoRoot, 'qa/db-probes/node_modules/pg'));

const raw = fs.readFileSync(path.join(serverRoot, 'src/main/resources/application-local.yml'), 'utf8');
const grab = (k) => raw.match(new RegExp('^\\s*' + k + ':\\s*(.+?)\\s*$', 'm'))?.[1]?.replace(/^['"]|['"]$/g, '');
const m = grab('url').match(/jdbc:postgresql:\/\/([^:/]+)(?::(\d+))?\/(.+?)(?:\?|$)/);

const c = new pg.Client({
  host: m[1], port: +(m[2] || 5432), database: m[3],
  user: grab('username'), password: grab('password')
});
await c.connect();

const r1 = await c.query("UPDATE library SET is_deleted=TRUE WHERE library_id != 'LIB-SEED0001'");
const r2 = await c.query("UPDATE folder SET is_deleted=TRUE WHERE folder_id NOT IN ('FD-SEED0001','FD-SEED0002')");
const r3 = await c.query("UPDATE library SET is_deleted=FALSE WHERE library_id = 'LIB-SEED0001'");
const r4 = await c.query("UPDATE folder SET is_deleted=FALSE WHERE folder_id IN ('FD-SEED0001','FD-SEED0002')");
const r5 = await c.query("UPDATE asset SET is_deleted=TRUE WHERE asset_id NOT IN ('AST-2026-04-00001','AST-2026-04-00002','AST-2026-04-00003')");
const r6 = await c.query("UPDATE asset SET is_deleted=FALSE WHERE asset_id IN ('AST-2026-04-00001','AST-2026-04-00002','AST-2026-04-00003')");
const r7 = await c.query("DELETE FROM ai_parse_task WHERE asset_id NOT IN (SELECT id FROM asset WHERE is_deleted=FALSE)");

console.log('libraries flipped deleted :', r1.rowCount);
console.log('folders   flipped deleted :', r2.rowCount);
console.log('seed library restored     :', r3.rowCount);
console.log('seed folders restored     :', r4.rowCount);
console.log('non-seed assets deleted   :', r5.rowCount);
console.log('seed assets restored      :', r6.rowCount);
console.log('orphan ai_parse_task del  :', r7.rowCount);

await c.end();
