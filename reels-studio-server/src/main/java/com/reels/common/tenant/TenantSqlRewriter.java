package com.reels.common.tenant;

import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.update.Update;

/**
 * 用 JSqlParser 给 SQL 语句追加租户过滤条件。
 * 支持 SELECT / UPDATE / DELETE(单表形式;不支持 UNION / WITH / 多表 UPDATE)。
 *
 * <p><b>BE-002 修复</b>:解析失败/非支持语句/UNION 等无法安全改写的情况,
 * 一律打 ERROR 日志 + 抛异常,严禁静默放行。静默放行会让本应被过滤的语句
 * 退化为全表扫描或全表写,造成跨租户数据泄露/破坏且无任何告警。</p>
 *
 * <p>UPDATE/DELETE 改写采用与 SELECT 相同的 WHERE 注入方式。需注意:
 * UPDATE/DELETE 不支持表别名形式 `UPDATE tbl t SET ...`(默认 PostgreSQL 方言),
 * 因此 @TenantScoped 的 table 字段对 UPDATE/DELETE 应填**真实表名**而非别名。</p>
 */
@Slf4j
public final class TenantSqlRewriter {

    private TenantSqlRewriter() {}

    /**
     * @param originalSql   原始 SELECT
     * @param table         表名(也用作 org_id/workspace_id 的列前缀)
     * @param orgId         当前组织 id
     * @param workspaceId   当前工作区 id(如果 workspaceScoped=true)
     * @param workspaceScoped 是否按 workspace 隔离
     * @return 改写后的 SQL
     * @throws TenantRewriteException 解析失败 / 非 SELECT / 无法处理的语句结构
     */
    public static String rewrite(String originalSql,
                                 String table,
                                 Long orgId,
                                 Long workspaceId,
                                 boolean workspaceScoped) {
        if (originalSql == null || orgId == null) {
            return originalSql;
        }
        Statement stmt;
        try {
            stmt = CCJSqlParserUtil.parse(originalSql);
        } catch (JSQLParserException e) {
            // BE-002:严禁静默放行
            log.error("[tenant-rewriter] PARSE FAILED, table={} orgId={} sql=\n{}",
                    table, orgId, originalSql, e);
            throw new TenantRewriteException(
                    "TenantSqlRewriter 无法解析 SQL,拒绝执行以避免跨租户泄露: " + e.getMessage(), e);
        }
        try {
            // SELECT
            if (stmt instanceof net.sf.jsqlparser.statement.select.Select select) {
                if (!(select instanceof PlainSelect plain)) {
                    log.error("[tenant-rewriter] UNSUPPORTED select shape (UNION/WITH/VALUES?), table={} sql=\n{}",
                            table, originalSql);
                    throw new TenantRewriteException(
                            "TenantSqlRewriter 暂不支持 UNION/WITH/VALUES 等复合 SELECT");
                }
                Expression existing = plain.getWhere();
                plain.setWhere(mergeWhere(existing, table, orgId, workspaceId, workspaceScoped));
                return plain.toString();
            }
            // UPDATE
            if (stmt instanceof Update update) {
                Expression existing = update.getWhere();
                update.setWhere(mergeWhere(existing, table, orgId, workspaceId, workspaceScoped));
                return update.toString();
            }
            // DELETE
            if (stmt instanceof Delete delete) {
                Expression existing = delete.getWhere();
                delete.setWhere(mergeWhere(existing, table, orgId, workspaceId, workspaceScoped));
                return delete.toString();
            }
            // INSERT 或其它语句:直接抛错,严禁静默放行
            log.error("[tenant-rewriter] UNSUPPORTED statement type {}, table={} sql=\n{}",
                    stmt.getClass().getSimpleName(), table, originalSql);
            throw new TenantRewriteException(
                    "TenantSqlRewriter 仅支持 SELECT/UPDATE/DELETE;INSERT 请在 VALUES 里显式提供 org_id/workspace_id");
        } catch (JSQLParserException e) {
            log.error("[tenant-rewriter] WHERE merge failed, table={} sql=\n{}", table, originalSql, e);
            throw new TenantRewriteException(
                    "TenantSqlRewriter 拼接 WHERE 条件失败: " + e.getMessage(), e);
        }
    }

    /** 在原有 WHERE 上 AND 拼租户条件;原 WHERE 为 null 时直接返回租户条件。 */
    private static Expression mergeWhere(Expression existing,
                                         String table,
                                         Long orgId,
                                         Long workspaceId,
                                         boolean workspaceScoped) throws JSQLParserException {
        StringBuilder cond = new StringBuilder()
                .append(table).append(".org_id = ").append(orgId);
        if (workspaceScoped && workspaceId != null) {
            cond.append(" AND ").append(table).append(".workspace_id = ").append(workspaceId);
        }
        if (existing == null) {
            return CCJSqlParserUtil.parseCondExpression(cond.toString());
        }
        // jsqlparser 5.0 的 Parenthesis 类已废弃且 setExpression 在 no-arg 构造后立即调用
        // 会 IndexOutOfBoundsException。这里通过字符串重新拼接 + 一次性 parse,
        // 保留原 existing 的括号精度(AND/OR 优先级)。
        String merged = "(" + cond + ") AND (" + existing + ")";
        return CCJSqlParserUtil.parseCondExpression(merged);
    }
}
