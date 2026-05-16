package com.reels.infrastructure.phash;

import com.reels.common.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 感知哈希(pHash · 64bit)计算服务(M1-Sprint3 · TASK-M1-011 · F3 P0 级)。
 *
 * <p>纯 Java 实现,无外部依赖:</p>
 * <ol>
 *   <li>缩放到 32×32 灰度</li>
 *   <li>对像素矩阵做 2D DCT</li>
 *   <li>取左上角 8×8 低频区(去掉 [0,0] 直流分量)</li>
 *   <li>以中位数为阈值生成 64bit 指纹(>= 中位数 → 1)</li>
 * </ol>
 *
 * <p>用途:M3 同质化预警 + M1-Sprint3 P0 级把 phash 写到 {@code asset_phashes}
 * 表(V4 已建)和 {@code ai_analysis_result.phash}(V6)。</p>
 *
 * <p>判定相似度:汉明距离 ≤ 5 视为「高度相似」(经验值,M3 调优)。</p>
 */
@Slf4j
@Service
public class PhashService {

    private static final int RESIZE = 32;
    private static final int LOW_FREQ = 8;

    /**
     * 从 jpg/png 文件计算 64bit pHash。
     *
     * @return 16 字符 hex 字符串(64 bit),便于存 VARCHAR(64)
     */
    public String compute(Path imagePath) {
        if (imagePath == null || !Files.exists(imagePath)) {
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
        BufferedImage img;
        try {
            img = ImageIO.read(imagePath.toFile());
        } catch (Exception e) {
            log.error("[phash] read failed: {}", imagePath, e);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
        if (img == null) {
            log.error("[phash] decode returned null: {}", imagePath);
            throw ErrorCode.AI_PROCESS_FAILED.toException();
        }
        return compute(img);
    }

    /**
     * 从 BufferedImage 计算 64bit pHash。
     */
    public String compute(BufferedImage source) {
        BufferedImage gray = toGray(source, RESIZE);
        double[][] pixels = new double[RESIZE][RESIZE];
        for (int y = 0; y < RESIZE; y++) {
            for (int x = 0; x < RESIZE; x++) {
                pixels[y][x] = (gray.getRGB(x, y) & 0xFF);
            }
        }
        double[][] dct = applyDct(pixels);

        // 取左上 8×8 低频区
        double[] low = new double[LOW_FREQ * LOW_FREQ];
        int idx = 0;
        for (int y = 0; y < LOW_FREQ; y++) {
            for (int x = 0; x < LOW_FREQ; x++) {
                low[idx++] = dct[y][x];
            }
        }
        // 中位数(剔除 dct[0][0] 直流分量再算)
        double[] forMedian = new double[low.length - 1];
        System.arraycopy(low, 1, forMedian, 0, forMedian.length);
        java.util.Arrays.sort(forMedian);
        double median = forMedian[forMedian.length / 2];

        long hash = 0L;
        for (int i = 0; i < 64; i++) {
            if (low[i] >= median) hash |= (1L << (63 - i));
        }
        return String.format("%016x", hash);
    }

    /**
     * 计算两个 hex pHash 的汉明距离(0~64)。
     */
    public int hammingDistance(String a, String b) {
        if (a == null || b == null || a.length() != 16 || b.length() != 16) return 64;
        long ha = Long.parseUnsignedLong(a, 16);
        long hb = Long.parseUnsignedLong(b, 16);
        return Long.bitCount(ha ^ hb);
    }

    private static BufferedImage toGray(BufferedImage src, int size) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, size, size, null);
        g.dispose();
        return out;
    }

    /**
     * 朴素 2D DCT-II 实现(N=32 时性能足够,毫秒级)。
     * 不引入第三方 DSP 库,保持 P0 级零外部依赖。
     */
    private static double[][] applyDct(double[][] input) {
        int n = input.length;
        double[][] coeff = buildCoefficients(n);
        double[][] tmp = new double[n][n];
        // 行变换
        for (int y = 0; y < n; y++) {
            for (int u = 0; u < n; u++) {
                double sum = 0;
                for (int x = 0; x < n; x++) sum += input[y][x] * coeff[u][x];
                tmp[y][u] = sum;
            }
        }
        // 列变换
        double[][] out = new double[n][n];
        for (int u = 0; u < n; u++) {
            for (int v = 0; v < n; v++) {
                double sum = 0;
                for (int y = 0; y < n; y++) sum += tmp[y][u] * coeff[v][y];
                out[v][u] = sum;
            }
        }
        return out;
    }

    private static double[][] buildCoefficients(int n) {
        double[][] c = new double[n][n];
        double sqrt2OverN = Math.sqrt(2.0 / n);
        double sqrt1OverN = Math.sqrt(1.0 / n);
        for (int u = 0; u < n; u++) {
            for (int x = 0; x < n; x++) {
                double base = Math.cos(((2 * x + 1) * u * Math.PI) / (2.0 * n));
                c[u][x] = (u == 0 ? sqrt1OverN : sqrt2OverN) * base;
            }
        }
        return c;
    }
}
