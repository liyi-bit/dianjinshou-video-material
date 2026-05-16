package com.reels.common;

import java.security.SecureRandom;

/**
 * 业务编码生成器。
 * M1 阶段用「前缀 + 8 字符大写 hex」作为业务编码,冲突概率 << 1e-9。
 * 更严肃的全局单调递增编码(如 AST-YYYY-MM-NNNNN)留到上传模块 TASK-M1-008。
 */
public final class CodeGenerator {

    private static final SecureRandom RNG = new SecureRandom();
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private CodeGenerator() {}

    public static String next(String prefix) {
        char[] buf = new char[8];
        byte[] bytes = new byte[4];
        RNG.nextBytes(bytes);
        for (int i = 0; i < 4; i++) {
            int b = bytes[i] & 0xFF;
            buf[i * 2]     = HEX[b >>> 4];
            buf[i * 2 + 1] = HEX[b & 0x0F];
        }
        return prefix + "-" + new String(buf);
    }
}
