package com.reels.common;

public enum ErrorCode {
    // 认证/授权
    BAD_CREDENTIALS(401001, "用户名或密码错误"),
    NOT_LOGIN(401002, "未登录或登录已过期"),
    NO_PERMISSION(403001, "无权访问该资源"),
    WORKSPACE_NOT_ACCESSIBLE(403002, "无权访问该工作区"),
    WORKSPACE_NOT_INITIALIZED(403003, "请先选择工作区"),

    // 资源
    USER_NOT_FOUND(404001, "用户不存在"),
    WORKSPACE_NOT_FOUND(404002, "工作区不存在"),
    LIBRARY_NOT_FOUND(404003, "素材库不存在"),
    FOLDER_NOT_FOUND(404004, "文件夹不存在"),
    FOLDER_NOT_EMPTY(400024, "文件夹非空，请先移出素材或删除子文件夹"),
    ASSET_NOT_FOUND(404005, "素材不存在"),

    // 请求
    INVALID_PARAM(400001, "请求参数不合法"),
    MALFORMED_BODY(400002, "请求体格式错误"),

    // 上传 / 采集
    UPLOAD_CHUNK_MISSING(400003, "分片未全部到齐"),
    URL_INVALID(400004, "URL 不合法"),

    // AI 手动解析(M1-019 调整 4)
    // 注:M1-Adjustments.md 原文写的是「400003 IDEMPOTENT_BUSY」,但 400003 已被
    // UPLOAD_CHUNK_MISSING 占用,本实现分配到 400005,契约 asset-ai-parse.http 与 curl
    // 冒烟脚本同步使用 400005。
    AI_PARSE_BUSY(400005, "该素材已有解析任务进行中"),
    AI_PARSE_LEVEL_INVALID(400006, "解析级别非法,只允许 P1 / P2"),
    AI_PARSE_TASK_NOT_FOUND(404017, "解析任务不存在"),
    AI_PARSE_TASK_NOT_DELETABLE(400007, "该任务正在运行或已完成,无法删除"),

    // M1-Sprint4 TASK-M1-016 系统设置 · 存储策略
    STORAGE_POLICY_IS_DEFAULT(400008, "默认存储策略不允许删除"),
    STORAGE_POLICY_NOT_FOUND(404006, "存储策略不存在"),

    // M1-Sprint4 TASK-M1-015 团队管理(brainstorming Q4+Q5)
    MEMBER_ALREADY_EXISTS(400009, "该用户已在当前工作区"),
    CANNOT_AFFECT_SELF(400010, "不能对自己执行该操作"),
    CANNOT_CHANGE_SELF_ROLE(400011, "不能修改自己的角色"),
    CANNOT_ASSIGN_ORG_ADMIN(400012, "仅组织管理员可授予组织管理员角色"),
    CANNOT_AFFECT_LAST_ORG_ADMIN(400013, "不能降级或移除最后一个组织管理员"),
    CANNOT_REMOVE_ORG_ADMIN_AS_WS_ADMIN(400014, "工作区管理员不能移除组织管理员"),
    EMAIL_ALREADY_REGISTERED(400027, "该邮箱已被注册"),
    MEMBER_NOT_FOUND(404007, "成员不存在"),

    // M1-Sprint4 TASK-M1-017 通知系统(brainstorming Q2)
    NOTIFICATION_NOT_FOUND(404008, "通知不存在"),

    // M2-Sprint1 TASK-M2-002 脚本 CRUD(brainstorming Q4)
    SCRIPT_NOT_FOUND(404009, "脚本不存在"),
    SCRIPT_STATUS_NOT_EDITABLE(400015, "当前状态的脚本不可编辑"),
    SCRIPT_VERSION_DUPLICATED(400016, "版本号已存在"),
    SCRIPT_TEMPLATE_NOT_FOUND(400017, "模板不存在"),
    SCRIPT_AI_GEN_NOT_ENABLED(501001, "AI 脚本生成将在 M3 阶段启用"),
    SCRIPT_AI_GEN_NO_CONTEXT(422001, "该素材暂无 AI 解析/口播稿/爆点数据,请先去解析"),
    SCRIPT_AI_GEN_PARSE_FAILED(500008, "模型返回内容无法解析为有效分镜"),
    SCRIPT_AI_GEN_TIMEOUT(504001, "模型响应超时,请稍后重试"),
    SCRIPT_AI_GEN_MULTI_NOT_SUPPORTED(501002, "多素材合并生成将在 M4 阶段支持"),

    // M2-Sprint2 TASK-M2-007 审核 API(brainstorming)
    REVIEW_NOT_FOUND(404010, "审核不存在"),
    REVIEW_COMMENT_NOT_FOUND(404011, "批注不存在"),
    REVIEW_STATUS_NOT_ALLOWED(400018, "当前审核状态不允许此操作"),
    REVIEW_TARGET_NOT_FOUND(400019, "审核目标不存在"),
    REVIEW_NOT_ASSIGNED(400020, "审核未分派审核人,不可开始"),

    // M2-Sprint3 TASK-M2-011 成品管理
    FINAL_NOT_FOUND(404012, "成品不存在"),
    FINAL_VIDEO_ASSET_INVALID(400021, "视频素材不存在或不属于当前工作区"),
    FINAL_STATUS_NOT_EDITABLE(400022, "当前状态的成品不可编辑"),
    FINAL_SCRIPT_NOT_FOUND(400023, "关联脚本不存在"),

    // P05 拉片工作台
    HOTSPOT_NOT_FOUND(404015, "爆点不存在"),
    HOTSPOT_COMMENT_NOT_FOUND(404016, "爆点评论不存在"),
    HOTSPOT_COMMENT_NOT_AUTHOR(403004, "只能操作自己发布的评论"),
    HOTSPOT_RANGE_INVALID(400026, "分析区间不合法"),

    // 标签管理
    TAG_LIBRARY_NOT_FOUND(404013, "标签库不存在"),
    TAG_PRESET_NOT_FOUND(404014, "预设标签不存在"),
    TAG_PRESET_DUPLICATE(400025, "标签名称已存在"),

    // 服务端
    INTERNAL_ERROR(500001, "服务器内部错误"),
    STORAGE_ERROR(500002, "对象存储操作失败"),
    CAPTURE_TOOL_UNAVAILABLE(500003, "采集工具不可用(yt-dlp 未安装)"),

    // AI 基础设施(M1-Sprint3)
    FFMPEG_UNAVAILABLE(500004, "FFmpeg 不可用或执行失败"),
    AI_PROCESS_FAILED(500006, "AI 分析任务执行失败"),
    DASHSCOPE_KEY_MISSING(500007, "通义千问 API key 未配置,P2 深度分析不可用"),

    // M3 腾讯云 ASR 切换
    TENCENT_ASR_KEY_MISSING(500009, "腾讯云 ASR 凭证未配置,请到系统设置填写 SecretId / SecretKey"),
    TENCENT_ASR_AUDIO_TOO_LARGE(400028, "音频超过腾讯云 ASR 上传上限(5MB),请缩短视频或降低码率"),
    TENCENT_ASR_TASK_FAILED(500010, "腾讯云 ASR 任务执行失败"),
    TENCENT_ASR_TIMEOUT(504002, "腾讯云 ASR 响应超时,请稍后重试"),

    // 工作区 CRUD
    WORKSPACE_NAME_DUPLICATE(400029, "同组织下已存在同名工作区"),
    LAST_WORKSPACE_CANNOT_DELETE(400030, "组织内最后一个工作区不可删除"),

    // 密码与邮箱自助/管理
    PASSWORD_SAME_AS_CURRENT(400031, "新密码与当前密码相同"),
    EMAIL_SAME_AS_CURRENT(400032, "新邮箱与当前邮箱相同"),

    // V43 脚本分镜预览帧
    SHOT_PREVIEW_INVALID_FORMAT(400033, "预览帧格式不合法(仅支持 JPG / PNG / WebP)"),
    SHOT_INDEX_OUT_OF_RANGE(400034, "分镜序号超出脚本范围"),
    SHOT_PREVIEW_ASSET_MISSING(400035, "该分镜未关联素材,无法自动抽帧,请手动上传"),
    SHOT_PREVIEW_UPLOAD_FAILED(500011, "预览帧上传失败"),
    SHOT_PREVIEW_EXTRACT_FAILED(500012, "从视频自动抽帧失败");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int code() { return code; }
    public String message() { return message; }

    public BusinessException toException() {
        return new BusinessException(code, message);
    }
}
