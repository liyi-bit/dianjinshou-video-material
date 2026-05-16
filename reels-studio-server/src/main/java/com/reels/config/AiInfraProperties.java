package com.reels.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * AI 基础设施配置(M1-Sprint3 起)。
 *
 * <p>所有外部二进制 / 模型 / 凭据通过 {@code reels.ai.*} 注入,
 * 默认走 PATH 内的 ffmpeg/ffprobe + 项目内 models 目录。
 * 真实凭据走 {@code application-local.yml}(gitignored)或环境变量。</p>
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "reels.ai")
public class AiInfraProperties {

    private final Ffmpeg ffmpeg = new Ffmpeg();
    private final Yunwu yunwu = new Yunwu();
    private final Worker worker = new Worker();
    private final Speech speech = new Speech();
    private final Vision vision = new Vision();
    private final Ytdlp ytdlp = new Ytdlp();

    @Data
    public static class Ffmpeg {
        /** ffmpeg 可执行文件路径,默认走 PATH。 */
        private String binary = "ffmpeg";
        /** ffprobe 可执行文件路径,默认走 PATH。 */
        private String probeBinary = "ffprobe";
        /** 单次进程超时秒数(防止挂死)。 */
        private int processTimeoutSeconds = 600;
        /** 临时输出目录(缩略图 / 关键帧 / SRT)。 */
        private String workDir = "target/ai-work";
    }

    /**
     * 云雾中转(yunwu.ai)配置。
     *
     * <p>云雾是 OpenAI 协议兼容中转站,一个 api-key 可以调用多家厂商的模型。
     * 具体使用的模型名称通过 UI(超管设置页)或 system_config 表动态配置，
     * 不再在 yml 里维护固定 preset 列表。</p>
     *
     * <p>实际 apiKey 可通过超管 AI 配置页写入 DB，或走 {@code application-local.yml}
     * 或环境变量 {@code REELS_AI_YUNWU_API_KEY} 覆写（DB 优先级最高）。</p>
     */
    @Data
    public static class Yunwu {
        /** 云雾 API key 兜底值（DB 中未配置时使用）。 */
        private String apiKey = "";
        /** 云雾 OpenAI 兼容网关 base URL(含 /v1 前缀)。 */
        private String baseUrl = "https://yunwu.ai/v1";
    }

    /**
     * AI 任务 Worker 配置(M1-Sprint3 Phase 3 · TASK-M1-012)。
     *
     * <p>默认**关闭**:M1-012 骨架阶段只建 class/bean,不真实消费 Redis Stream,
     * 避免破坏 M1-008 的 27/27 curl 基线(基线只 assert 上传 API 的响应 + DB 行,
     * 未 assert task 是否真被处理)。M1-012 中段联调时再由用户把 enabled 改为 true。</p>
     */
    @Data
    public static class Worker {
        /** 是否启动 Redis Stream 消费者线程(默认 false,骨架阶段)。 */
        private boolean enabled = false;
        /** 是否在 enqueue 时 XADD 到 Redis Stream(默认 false,骨架阶段)。 */
        private boolean streamPublish = false;
        /** 单次 XREAD block 的毫秒数(worker 阻塞等消息上限,默认 1 秒)。 */
        private int blockPollMs = 1000;
        /** Stream key 前缀,拼接为 {prefix}:p0 / :p1 / :p2 / :p3。 */
        private String streamKeyPrefix = "ai:queue";
        /** 消费者组名。 */
        private String consumerGroup = "ai-workers";
        /** 消费者实例名(M1-012b 联调时可配不同值给多实例)。 */
        private String consumerName = "worker-1";
    }

    /**
     * 语音识别引擎选择。
     *
     * <p>当前唯一启用值:{@code tencent-cloud-asr}(腾讯云 ASR,中文方言识别)。</p>
     *
     * <p>{@code secretId} / {@code secretKey} 为全局兜底凭证,优先级低于工作区
     * {@code workspace.settings::jsonb} 里的独立配置。若工作区未单独配置,则自动
     * 回退到此处的全局值。真实凭证走 {@code application-local.yml} 或环境变量注入,
     * 不要写死在本文件。</p>
     */
    @Data
    public static class Speech {
        /** 引擎 key,对应 {@code @ConditionalOnProperty(havingValue=...)}。 */
        private String engine = "tencent-cloud-asr";
        /** 腾讯云 ASR SecretId 全局兜底,工作区未单独配置时使用。 */
        private String secretId = "";
        /** 腾讯云 ASR SecretKey 全局兜底,工作区未单独配置时使用。 */
        private String secretKey = "";
    }

    /**
     * 视觉分析引擎选择(M1-023 调整 6 铺路)。
     *
     * <p>M1 默认 {@code qwen-vl-max}(通义千问 VL,需 DashScope key)。
     * 支持 {@code stub}(no-key fallback,返回固定假标签,用于本地联调 / CI)。
     * M3 追加 {@code openai-compatible}(通用 OpenAI 兼容协议,5 预设 + Prompt 模板)。</p>
     */
    @Data
    public static class Vision {
        /**
         * 视觉引擎默认 code。用户触发时未显式传 engine 则走这个。
         * 全部模型走云雾中转,默认选通义千问 VL Max(走云雾)。
         * 已知值:{@code yunwu-*}(yml 里配的 yunwu.presets.code)/
         * {@code stub}(无 key 本地回退)。
         */
        private String defaultEngine = "qwen-vl-max-latest";
        /** 是否在前端引擎列表里追加 stub 引擎(本地调试用)。 */
        private boolean stubAvailable = false;
        /**
         * 视频直传 URL 模式开关。
         *
         * <p>{@code false}（默认）：走 FFmpeg 本地提帧 → base64 → image_url 数组，兼容所有存储。</p>
         * <p>{@code true}：跳过本地提帧，直接把存储 presigned URL 以 video_url 类型传给 API。
         * 要求存储的 presigned URL 必须公网可访问（生产 COS/OSS 可用，本地 MinIO 不可用）。</p>
         *
         * <p>fps 参数控制 API 侧提帧频率（0.1~10，默认 2.0），可通过 {@code video-url-fps} 配置。</p>
         */
        private boolean videoUrlMode = false;
        /** URL 模式下传给 API 的 fps 参数（每秒提帧数），范围 0.1~10。 */
        private float videoUrlFps = 2.0f;
    }

    /**
     * yt-dlp 解析配置(P3.4 · 抖音/B站/小红书等 SPA 视频站)。
     *
     * <p>对于直链 mp4/webm 等,fetcher 仍走纯 Java HttpClient;
     * 对于 SPA 站点,先用 yt-dlp 解析出真实直链 + 必要 Header 再下载。</p>
     */
    @Data
    public static class Ytdlp {
        /** 是否启用 yt-dlp 解析(false 时所有 URL 都走纯 Java 直连)。 */
        private boolean enabled = false;
        /** yt-dlp 可执行文件路径。Windows 安装到 %APPDATA%/Python/Python3xx/Scripts/yt-dlp.exe。 */
        private String binary = "yt-dlp";
        /** 命令超时秒数。 */
        private int timeoutSeconds = 120;
        /** Netscape 格式 cookies.txt 路径,空则不传 --cookies。 */
        private String cookiesFile = "";
        /** 仅这些 host(及子域)走 yt-dlp,空则对所有非直链 URL 都尝试。 */
        private java.util.List<String> hostWhitelist = java.util.List.of(
                "douyin.com", "iesdouyin.com", "tiktok.com",
                "bilibili.com", "b23.tv",
                "xiaohongshu.com", "xhslink.com",
                "kuaishou.com",
                "youtube.com", "youtu.be"
        );
    }
}
