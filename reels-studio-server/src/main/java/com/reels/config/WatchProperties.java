package com.reels.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * TASK-M1-013 · 目录监听服务配置。
 *
 * <p>默认 {@code enabled=false},只有在 {@code application-local.yml} 明确覆写打开才会启动监听线程。
 * 每个 {@code directories[]} 元素描述一个被监听的目录,和它绑定的目标 org/workspace/library/folder。</p>
 *
 * <p>关键约束(plan §TASK-M1-013 + M1-022 修订 · 调整 4):监听器只做 P0(ffprobe + 缩略图 + pHash),
 * 严禁调用 P1/P2 入队。</p>
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "reels.watch")
public class WatchProperties {

    /** 是否启动目录监听线程,默认 false。 */
    private boolean enabled = false;

    /** 扫描间隔秒,默认 2s(足够响应,避免空转)。 */
    private int scanIntervalSeconds = 2;

    /** 文件大小连续多少秒不变才认为写完(避免读到半个文件)。 */
    private int stableWindowSeconds = 3;

    /** 被监听的目录列表(多个)。 */
    private List<Dir> directories = new ArrayList<>();

    @Data
    public static class Dir {
        /** 被监听的本地路径,绝对路径或相对 cwd。 */
        private String path;
        /** 目标 org(super admin 可绕过权限)。 */
        private Long orgId;
        /** 目标 workspace。 */
        private Long workspaceId;
        /** 目标 library(必须属于上面的 workspace,启动时自检)。 */
        private Long libraryId;
        /** 目标 folder(可空,放 library 根目录)。 */
        private Long folderId;
        /** 写入 asset.created_by 字段的用户 id(通常是 system 账户或管理员)。 */
        private Long createdBy;
    }
}
