package com.reels.common.tenant;

import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.sql.Connection;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MyBatis 插件:在 SELECT 执行前,若对应 Mapper 方法带有 {@link TenantScoped},
 * 通过 {@link TenantSqlRewriter} 自动追加 WHERE org_id/workspace_id 过滤。
 * <p>
 * 超级管理员直通;无 tenant 上下文但方法被 @TenantScoped 标记的情况打 WARN 不拦截
 * (避免启动阶段的内部查询被误伤;业务 Controller 走 PermissionInterceptor 先拦)。
 */
@Slf4j
@Component
@Intercepts({
        @Signature(type = StatementHandler.class, method = "prepare",
                   args = {Connection.class, Integer.class})
})
public class TenantSqlInterceptor implements Interceptor {

    /** 缓存 MappedStatement id → @TenantScoped(Optional.empty() 表示查过但无注解) */
    private final ConcurrentHashMap<String, Optional<TenantScoped>> cache = new ConcurrentHashMap<>();

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        StatementHandler handler = (StatementHandler) invocation.getTarget();
        MetaObject meta = SystemMetaObject.forObject(handler);
        MappedStatement ms = (MappedStatement) meta.getValue("delegate.mappedStatement");

        Optional<TenantScoped> opt = cache.computeIfAbsent(ms.getId(), this::loadAnnotation);
        if (opt.isEmpty()) {
            return invocation.proceed();
        }
        TenantScoped scoped = opt.get();

        // 超管绕过(force=true 时强制过滤,超管也受当前 workspace 约束)
        if (TenantContext.isSuperAdmin() && !scoped.force()) {
            return invocation.proceed();
        }

        Long orgId = TenantContext.orgId();
        if (orgId == null) {
            // 无租户上下文(未选工作区)→ 这类查询本应被 PermissionInterceptor 拦住
            log.warn("TenantScoped query without tenant context: {}", ms.getId());
            return invocation.proceed();
        }
        Long wsId = TenantContext.workspaceId();

        BoundSql boundSql = handler.getBoundSql();
        String original = boundSql.getSql();
        String rewritten = TenantSqlRewriter.rewrite(
                original, scoped.table(), orgId, wsId, scoped.workspaceScoped());

        if (!rewritten.equals(original)) {
            meta.setValue("delegate.boundSql.sql", rewritten);
            if (log.isDebugEnabled()) {
                log.debug("[tenant] {} -> {}", original.replaceAll("\\s+", " "),
                        rewritten.replaceAll("\\s+", " "));
            }
        }
        return invocation.proceed();
    }

    private Optional<TenantScoped> loadAnnotation(String statementId) {
        int dot = statementId.lastIndexOf('.');
        if (dot < 0) return Optional.empty();
        String className = statementId.substring(0, dot);
        String methodName = statementId.substring(dot + 1);
        try {
            Class<?> clazz = Class.forName(className);
            for (Method m : clazz.getMethods()) {
                if (m.getName().equals(methodName)) {
                    TenantScoped ann = m.getAnnotation(TenantScoped.class);
                    if (ann != null) return Optional.of(ann);
                }
            }
        } catch (ClassNotFoundException ignored) {
            // MappedStatement id 可能来自 XML namespace,没有对应 class 时跳过
        }
        return Optional.empty();
    }
}
