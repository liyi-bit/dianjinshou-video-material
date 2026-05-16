package com.reels.infrastructure.ffmpeg;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reels.common.ErrorCode;
import com.reels.config.AiInfraProperties;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * FFprobe 元数据探测(M1-Sprint3 · TASK-M1-011 · F3 P0 级)。
 *
 * <p>调用 {@code ffprobe -v quiet -print_format json -show_format -show_streams} 拿
 * JSON,然后映射到 {@link ProbeResult}。</p>
 *
 * <p>使用方:{@link com.reels.module.ai.queue.AiTaskEnqueueService} 关联的
 * {@code AiAnalysisPipeline.runP0()}(M1-012 启用)。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FFprobeService {

    private final AiInfraProperties aiInfraProperties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 探测一个本地媒体文件的元数据。
     *
     * @param mediaPath 本地文件绝对/相对路径
     * @return 元数据(duration / width / height / bitrate / format / videoCodec / audioCodec)
     */
    public ProbeResult probe(Path mediaPath) {
        if (mediaPath == null || !Files.exists(mediaPath)) {
            log.warn("[ffprobe] file not found: {}", mediaPath);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
        AiInfraProperties.Ffmpeg cfg = aiInfraProperties.getFfmpeg();
        List<String> cmd = List.of(
                cfg.getProbeBinary(),
                "-v", "quiet",
                "-print_format", "json",
                "-show_format",
                "-show_streams",
                mediaPath.toAbsolutePath().toString()
        );
        log.debug("[ffprobe] exec: {}", String.join(" ", cmd));

        Process proc;
        try {
            proc = new ProcessBuilder(cmd).redirectErrorStream(false).start();
        } catch (Exception e) {
            log.error("[ffprobe] start failed", e);
            throw ErrorCode.FFMPEG_UNAVAILABLE.toException();
        }

        String stdout;
        try (InputStream in = proc.getInputStream()) {
            stdout = readAll(in);
            boolean done = proc.waitFor(cfg.getProcessTimeoutSeconds(), TimeUnit.SECONDS);
            if (!done) {
                proc.destroyForcibly();
                log.error("[ffprobe] timed out after {}s", cfg.getProcessTimeoutSeconds());
                throw ErrorCode.AI_PROCESS_FAILED.toException();
            }
            if (proc.exitValue() != 0) {
                String err = readAllSafe(proc.getErrorStream());
                log.error("[ffprobe] non-zero exit={} stderr={}", proc.exitValue(), trimErr(err));
                throw ErrorCode.AI_PROCESS_FAILED.toException();
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        } catch (Exception e) {
            log.error("[ffprobe] read failed", e);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }

        try {
            JsonNode root = objectMapper.readTree(stdout);
            return parse(root);
        } catch (Exception e) {
            log.error("[ffprobe] parse failed: {}", stdout, e);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
    }

    private ProbeResult parse(JsonNode root) {
        ProbeResult r = new ProbeResult();
        JsonNode format = root.path("format");
        if (format.isObject()) {
            r.setDurationSeconds(format.path("duration").asDouble(0));
            r.setBitrate(format.path("bit_rate").asLong(0));
            r.setFormatName(format.path("format_name").asText(null));
            r.setSizeBytes(format.path("size").asLong(0));
        }
        for (JsonNode stream : root.path("streams")) {
            String type = stream.path("codec_type").asText("");
            if ("video".equals(type) && r.getVideoCodec() == null) {
                r.setVideoCodec(stream.path("codec_name").asText(null));
                r.setWidth(stream.path("width").asInt(0));
                r.setHeight(stream.path("height").asInt(0));
                String fr = stream.path("avg_frame_rate").asText("0/0");
                r.setFrameRate(parseFraction(fr));
            } else if ("audio".equals(type) && r.getAudioCodec() == null) {
                r.setAudioCodec(stream.path("codec_name").asText(null));
                r.setAudioSampleRate(stream.path("sample_rate").asInt(0));
                r.setAudioChannels(stream.path("channels").asInt(0));
            }
        }
        return r;
    }

    private static double parseFraction(String s) {
        if (s == null || s.isBlank()) return 0;
        int slash = s.indexOf('/');
        if (slash < 0) {
            try { return Double.parseDouble(s); } catch (NumberFormatException e) { return 0; }
        }
        try {
            double num = Double.parseDouble(s.substring(0, slash));
            double den = Double.parseDouble(s.substring(slash + 1));
            return den == 0 ? 0 : num / den;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        return out.toString();
    }

    private static String readAllSafe(InputStream in) {
        try { return readAll(in); } catch (Exception e) { return ""; }
    }

    private static String trimErr(String err) {
        if (err == null) return "";
        return err.length() > 500 ? err.substring(0, 500) + "..." : err;
    }

    @Data
    public static class ProbeResult {
        private double durationSeconds;
        private long bitrate;
        private long sizeBytes;
        private String formatName;
        private Integer width;
        private Integer height;
        private String videoCodec;
        private double frameRate;
        private String audioCodec;
        private Integer audioSampleRate;
        private Integer audioChannels;
    }
}
