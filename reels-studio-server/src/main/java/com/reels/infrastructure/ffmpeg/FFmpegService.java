package com.reels.infrastructure.ffmpeg;

import com.reels.common.ErrorCode;
import com.reels.config.AiInfraProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * FFmpeg 调用服务(M1-Sprint3 · TASK-M1-011)。
 *
 * <p>三个核心方法对应三级管线的不同阶段:</p>
 * <ul>
 *   <li>{@link #extractThumbnail} —— P0 级缩略图(单帧)</li>
 *   <li>{@link #extractKeyframes} —— P2 级 5 关键帧(供通义千问 VL 看图)</li>
 *   <li>{@link #extractAudio} —— P1 级音轨抽取(16kHz MP3,供腾讯云 ASR)</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FFmpegService {

    private final AiInfraProperties aiInfraProperties;

    /**
     * 在指定时间点提取一帧 JPG 缩略图。
     *
     * @param input  输入媒体文件
     * @param atSec  时间点(秒);通常用 1 秒避开第 0 帧黑屏
     * @param output 目标 jpg 文件路径
     */
    public void extractThumbnail(Path input, double atSec, Path output) {
        ensureFile(input);
        ensureParentDir(output);
        List<String> cmd = List.of(
                aiInfraProperties.getFfmpeg().getBinary(),
                "-y",
                "-ss", String.valueOf(atSec),
                "-i", input.toAbsolutePath().toString(),
                "-frames:v", "1",
                "-vf", "scale=480:-2",
                "-q:v", "3",
                output.toAbsolutePath().toString()
        );
        runFfmpeg(cmd, "extractThumbnail");
    }

    /**
     * 等距抽取 N 帧关键帧(P2 用,默认 5 帧)。
     *
     * @param input    输入媒体
     * @param outputDir 目标目录,产物 frame-1.jpg ... frame-N.jpg
     * @param count    抽帧数量,通常 5
     * @return 实际产出文件列表(按时间顺序)
     */
    public List<Path> extractKeyframes(Path input, Path outputDir, int count) {
        ensureFile(input);
        if (count <= 0) count = 5;
        try { Files.createDirectories(outputDir); } catch (Exception e) {
            log.error("[ffmpeg] mkdir failed: {}", outputDir, e);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
        // fps=count/duration 通过 ffprobe 已知 duration 由调用方传,这里走 thumbnail filter 取最显著的 N 帧
        Path pattern = outputDir.resolve("frame-%d.jpg");
        List<String> cmd = List.of(
                aiInfraProperties.getFfmpeg().getBinary(),
                "-y",
                "-i", input.toAbsolutePath().toString(),
                "-vf", "thumbnail,scale=640:-2",
                "-frames:v", String.valueOf(count),
                "-vsync", "vfr",
                "-q:v", "3",
                pattern.toAbsolutePath().toString()
        );
        runFfmpeg(cmd, "extractKeyframes");

        List<Path> out = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            Path p = outputDir.resolve("frame-" + i + ".jpg");
            if (Files.exists(p)) out.add(p);
        }
        return out;
    }

    /**
     * 抽取音轨为 16kHz 单声道 MP3 · M3 腾讯云 ASR 前置步骤。
     *
     * <p>等价命令:</p>
     * <pre>
     * ffmpeg -y -i input.mp4 -vn -ac 1 -ar 16000 -c:a libmp3lame -b:a 16k out.mp3
     * </pre>
     *
     * <p>16k 单声道 + 16kbps 低码率:1-5 分钟 reels 内容约 120KB~600KB,
     * 远小于腾讯云 ASR 录音文件识别 `Data` 字段的 5MB base64 上限。</p>
     *
     * @param input  输入媒体(任意带音轨的格式)
     * @param outMp3 目标 mp3 文件路径
     */
    public void extractAudio(Path input, Path outMp3) {
        ensureFile(input);
        ensureParentDir(outMp3);
        List<String> cmd = List.of(
                aiInfraProperties.getFfmpeg().getBinary(),
                "-y",
                "-i", input.toAbsolutePath().toString(),
                "-vn",
                "-ac", "1",
                "-ar", "16000",
                "-c:a", "libmp3lame",
                "-b:a", "16k",
                outMp3.toAbsolutePath().toString()
        );
        runFfmpeg(cmd, "extractAudio");
    }

    // ------------------------------------------------------------ helpers

    private void runFfmpeg(List<String> cmd, String op) {
        AiInfraProperties.Ffmpeg cfg = aiInfraProperties.getFfmpeg();
        log.info("[ffmpeg/{}] exec: {}", op, String.join(" ", cmd));
        Process proc;
        try {
            proc = new ProcessBuilder(cmd).redirectErrorStream(false).start();
        } catch (Exception e) {
            log.error("[ffmpeg/{}] start failed", op, e);
            throw ErrorCode.FFMPEG_UNAVAILABLE.toException();
        }
        // 排干 stderr / stdout 防止管道阻塞
        StreamCollector errCollector = new StreamCollector(proc.getErrorStream());
        StreamCollector outCollector = new StreamCollector(proc.getInputStream());
        errCollector.start();
        outCollector.start();
        try {
            boolean done = proc.waitFor(cfg.getProcessTimeoutSeconds(), TimeUnit.SECONDS);
            if (!done) {
                proc.destroyForcibly();
                log.error("[ffmpeg/{}] timeout {}s", op, cfg.getProcessTimeoutSeconds());
                throw ErrorCode.AI_PROCESS_FAILED.toException();
            }
            errCollector.join(2000);
            outCollector.join(2000);
            if (proc.exitValue() != 0) {
                log.error("[ffmpeg/{}] non-zero exit={} stderr={}",
                        op, proc.exitValue(), trimErr(errCollector.getResult()));
                throw ErrorCode.AI_PROCESS_FAILED.toException();
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
    }

    private static void ensureFile(Path p) {
        if (p == null || !Files.exists(p)) {
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
    }

    private static void ensureParentDir(Path p) {
        try {
            Path parent = p.getParent();
            if (parent != null) Files.createDirectories(parent);
        } catch (Exception e) {
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
    }

    private static String trimErr(String err) {
        if (err == null) return "";
        // ffmpeg 错误一般在 stderr 尾部,留 tail 1500 字符
        return err.length() > 1500 ? "..." + err.substring(err.length() - 1500) : err;
    }


    /**
     * 后台线程把子进程的某条流读完(防止管道塞满导致挂死)。
     */
    private static class StreamCollector extends Thread {
        private final InputStream in;
        private final ByteArrayOutputStream buf = new ByteArrayOutputStream();

        StreamCollector(InputStream in) {
            this.in = in;
            setDaemon(true);
        }

        @Override
        public void run() {
            try {
                byte[] tmp = new byte[4096];
                int n;
                while ((n = in.read(tmp)) != -1) buf.write(tmp, 0, n);
            } catch (Exception ignore) {
                // 进程死了流也死了,忽略
            }
        }

        String getResult() {
            return buf.toString();
        }
    }
}
