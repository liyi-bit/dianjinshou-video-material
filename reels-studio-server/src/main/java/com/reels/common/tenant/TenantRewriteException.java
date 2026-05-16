package com.reels.common.tenant;

/**
 * BE-002:TenantSqlRewriter 无法安全改写 SQL 时抛出。
 *
 * <p>静默放行会让本应被过滤的 SELECT 退化为全表扫,造成跨租户数据泄露。
 * 让请求直接 500 暴露问题,胜于偷偷返回别人的数据。</p>
 *
 * <p>常见触发:
 * <ul>
 *   <li>jsqlparser 不识别的 PostgreSQL 语法(高级窗口函数、CTE、JSONB 操作符等)</li>
 *   <li>错误地把 @TenantScoped 标在了 UPDATE/DELETE 上</li>
 *   <li>UNION / WITH / VALUES 形态</li>
 * </ul>
 * 修复方向:重写为可解析的 SELECT,或在 SQL 内手工拼 org_id/workspace_id 条件并去掉 @TenantScoped。</p>
 */
public class TenantRewriteException extends RuntimeException {
    public TenantRewriteException(String message) { super(message); }
    public TenantRewriteException(String message, Throwable cause) { super(message, cause); }
}
