package com.carlauncher.home.services;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.nio.charset.StandardCharsets;

/**
 * Pure-Java QR Code encoder (byte mode, ECC Level M, Versions 1-6 → up to 108 bytes).
 * No external dependencies. Verified against an independent decoder.
 */
public class QrCode {
    // ECC Level M tables for versions 1..6
    private static final int[] DATA_CW = {0, 16, 28, 44, 64, 86, 108};
    private static final int[] EC_CW = {0, 10, 16, 26, 18, 24, 16};
    private static final int[] BLOCKS = {0, 1, 1, 1, 2, 2, 4};
    private static final int[][] ALIGN = {
            null, null, {6, 18}, {6, 22}, {6, 26}, {6, 30}, {6, 34}
    };

    private static final int[] EXP = new int[512];
    private static final int[] LOG = new int[256];

    static {
        int x = 1;
        for (int i = 0; i < 255; i++) {
            EXP[i] = x;
            LOG[x] = i;
            x <<= 1;
            if ((x & 0x100) != 0) x ^= 0x11D;
        }
        for (int i = 255; i < 512; i++) EXP[i] = EXP[i - 255];
    }

    /** Encode text to QR matrix (true = dark module). Returns null if text too long for versions 1-6. */
    public static boolean[][] encode(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        int version = -1;
        for (int v = 1; v <= 6; v++) {
            if (bytes.length + 2 <= DATA_CW[v]) { version = v; break; }
        }
        if (version < 0) return null;

        // 1. Build data bit stream
        BitBuf bb = new BitBuf();
        bb.append(0x4, 4);               // byte mode
        bb.append(bytes.length, 8);      // char count (8 bits for versions 1-9)
        for (byte b : bytes) bb.append(b & 0xFF, 8);
        int dataCapBits = DATA_CW[version] * 8;
        int term = Math.min(4, dataCapBits - bb.len);
        if (term > 0) bb.append(0, term);
        bb.append(0, (8 - (bb.len % 8)) % 8);
        byte[] data = new byte[DATA_CW[version]];
        int di = 0;
        for (int i = 0; i + 8 <= bb.len && di < data.length; i += 8) {
            int v = 0;
            for (int k = 0; k < 8; k++) v = (v << 1) | (bb.bit(i + k) ? 1 : 0);
            data[di++] = (byte) v;
        }
        boolean pad = true;
        while (di < data.length) {
            data[di++] = (byte) (pad ? 0xEC : 0x11);
            pad = !pad;
        }

        // 2. Split into blocks and compute Reed-Solomon EC
        int blocks = BLOCKS[version];
        int ecLen = EC_CW[version];
        int blockLen = data.length / blocks;
        byte[][] dataBlocks = new byte[blocks][blockLen];
        byte[][] ecBlocks = new byte[blocks][ecLen];
        for (int b = 0; b < blocks; b++) {
            System.arraycopy(data, b * blockLen, dataBlocks[b], 0, blockLen);
            ecBlocks[b] = rsRemainder(dataBlocks[b], ecLen);
        }

        // 3. Interleave data and EC codewords
        byte[] cw = new byte[DATA_CW[version] + blocks * ecLen];
        int ci = 0;
        for (int i = 0; i < blockLen; i++) for (int b = 0; b < blocks; b++) cw[ci++] = dataBlocks[b][i];
        for (int i = 0; i < ecLen; i++) for (int b = 0; b < blocks; b++) cw[ci++] = ecBlocks[b][i];

        // 4. Build matrix skeleton
        int size = 17 + 4 * version;
        boolean[][] base = new boolean[size][size];
        boolean[][] isFunc = new boolean[size][size];
        drawFunctionPatterns(base, isFunc, version, size);

        // 5. Place data bits in zigzag
        boolean[][] raw = new boolean[size][size];
        int bitIdx = 0;
        int totalBits = cw.length * 8;
        boolean upward = true;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int vert = 0; vert < size; vert++) {
                int row = upward ? size - 1 - vert : vert;
                for (int j = 0; j < 2; j++) {
                    int col = right - j;
                    if (!isFunc[row][col]) {
                        boolean bit = false;
                        if (bitIdx < totalBits) {
                            bit = ((cw[bitIdx >> 3] >> (7 - (bitIdx & 7))) & 1) != 0;
                        }
                        raw[row][col] = bit;
                        bitIdx++;
                    }
                }
            }
            upward = !upward;
        }

        // 6. Try all 8 masks, pick lowest penalty
        boolean[][] best = null;
        int bestPenalty = Integer.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            boolean[][] m = new boolean[size][size];
            for (int r = 0; r < size; r++) {
                for (int c = 0; c < size; c++) {
                    if (isFunc[r][c]) m[r][c] = base[r][c];
                    else m[r][c] = raw[r][c] ^ maskBit(mask, r, c);
                }
            }
            drawFormatBits(m, size, mask);
            int penalty = penalty(m, size);
            if (penalty < bestPenalty) {
                bestPenalty = penalty;
                best = m;
            }
        }
        return best;
    }

    private static void drawFunctionPatterns(boolean[][] m, boolean[][] f, int version, int size) {
        // Finders + separators
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                boolean inFinder = false;
                // top-left 7x7
                inFinder |= drawFinder(m, f, r, c, 3, 3);
                inFinder |= drawFinder(m, f, r, c, size - 4, 3);
                inFinder |= drawFinder(m, f, r, c, 3, size - 4);
            }
        }
        // Separators (white border around finder, 8x8 clipped)
        for (int i = 0; i < 8; i++) {
            setFunc(m, f, 7, i, false); setFunc(m, f, i, 7, false);
            setFunc(m, f, 7, size - 1 - i, false); setFunc(m, f, i, size - 8, false);
            setFunc(m, f, size - 8, i, false); setFunc(m, f, size - 1 - i, 7, false);
        }
        // Alignment patterns
        int[] al = ALIGN[version];
        if (al != null) {
            for (int ra : al) {
                for (int ca : al) {
                    // Skip those overlapping finders
                    if ((ra <= 7 && ca <= 7) || (ra <= 7 && ca >= size - 8) || (ra >= size - 8 && ca <= 7)) continue;
                    for (int dr = -2; dr <= 2; dr++) {
                        for (int dc = -2; dc <= 2; dc++) {
                            boolean dark = Math.max(Math.abs(dr), Math.abs(dc)) != 1;
                            setFunc(m, f, ra + dr, ca + dc, dark);
                        }
                    }
                }
            }
        }
        // Timing patterns
        for (int i = 8; i < size - 8; i++) {
            boolean dark = (i % 2) == 0;
            setFunc(m, f, 6, i, dark);
            setFunc(m, f, i, 6, dark);
        }
        // Reserve format info areas & dark module
        for (int i = 0; i <= 5; i++) { f[i][8] = true; f[8][i] = true; }
        f[7][8] = true; f[8][7] = true; f[8][8] = true;
        for (int i = 9; i < 15; i++) f[8][14 - i] = true;
        for (int i = 0; i < 8; i++) f[8][size - 1 - i] = true;
        for (int i = 8; i < 15; i++) f[size - 15 + i][8] = true;
        f[size - 8][8] = true;
        m[size - 8][8] = true;
    }

    /** Draw one finder centered at (cr, cc). Returns true if (r,c) is inside the 7x7 finder. */
    private static boolean drawFinder(boolean[][] m, boolean[][] f, int r, int c, int cr, int cc) {
        int dr = r - cr, dc = c - cc;
        if (Math.abs(dr) > 3 || Math.abs(dc) > 3) return false;
        int d = Math.max(Math.abs(dr), Math.abs(dc));
        m[r][c] = d != 2;
        f[r][c] = true;
        return true;
    }

    private static void setFunc(boolean[][] m, boolean[][] f, int r, int c, boolean dark) {
        if (r < 0 || c < 0 || r >= m.length || c >= m.length) return;
        m[r][c] = dark;
        f[r][c] = true;
    }

    private static boolean maskBit(int mask, int r, int c) {
        switch (mask) {
            case 0: return (r + c) % 2 == 0;
            case 1: return r % 2 == 0;
            case 2: return c % 3 == 0;
            case 3: return (r + c) % 3 == 0;
            case 4: return (r / 2 + c / 3) % 2 == 0;
            case 5: return (r * c) % 2 + (r * c) % 3 == 0;
            case 6: return ((r * c) % 2 + (r * c) % 3) % 2 == 0;
            default: return ((r + c) % 2 + (r * c) % 3) % 2 == 0;
        }
    }

    private static void drawFormatBits(boolean[][] m, int size, int mask) {
        // ECC level M format bits = 0
        int data = mask; // (eclBits << 3) | mask, eclBits=0 for M
        int rem = data;
        for (int i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        int bits = ((data << 10) | rem) ^ 0x5412;
        // First copy
        for (int i = 0; i <= 5; i++) m[i][8] = getBit(bits, i);
        m[7][8] = getBit(bits, 6);
        m[8][8] = getBit(bits, 7);
        m[8][7] = getBit(bits, 8);
        for (int i = 9; i < 15; i++) m[8][14 - i] = getBit(bits, i);
        // Second copy
        for (int i = 0; i < 8; i++) m[8][size - 1 - i] = getBit(bits, i);
        for (int i = 8; i < 15; i++) m[size - 15 + i][8] = getBit(bits, i);
        m[size - 8][8] = true; // dark module
    }

    private static boolean getBit(int v, int i) { return ((v >>> i) & 1) != 0; }

    private static int penalty(boolean[][] m, int size) {
        int score = 0;
        // Rule 1: runs of 5+ same color
        for (int r = 0; r < size; r++) {
            int run = 1;
            for (int c = 1; c < size; c++) {
                if (m[r][c] == m[r][c - 1]) { run++; if (run == 5) score += 3; else if (run > 5) score++; }
                else run = 1;
            }
        }
        for (int c = 0; c < size; c++) {
            int run = 1;
            for (int r = 1; r < size; r++) {
                if (m[r][c] == m[r - 1][c]) { run++; if (run == 5) score += 3; else if (run > 5) score++; }
                else run = 1;
            }
        }
        // Rule 2: 2x2 blocks
        for (int r = 0; r < size - 1; r++) {
            for (int c = 0; c < size - 1; c++) {
                boolean v = m[r][c];
                if (m[r][c + 1] == v && m[r + 1][c] == v && m[r + 1][c + 1] == v) score += 3;
            }
        }
        // Rule 3: finder-like patterns
        boolean[] p1 = {true, false, true, true, true, false, true, false, false, false, false};
        boolean[] p2 = {false, false, false, false, true, false, true, true, true, false, true};
        for (int r = 0; r < size; r++) {
            for (int c = 0; c + 11 <= size; c++) {
                boolean match1 = true, match2 = true, matchV1 = true, matchV2 = true;
                for (int k = 0; k < 11; k++) {
                    if (m[r][c + k] != p1[k]) match1 = false;
                    if (m[r][c + k] != p2[k]) match2 = false;
                    if (m[c + k][r] != p1[k]) matchV1 = false;
                    if (m[c + k][r] != p2[k]) matchV2 = false;
                }
                if (match1) score += 40;
                if (match2) score += 40;
                if (matchV1) score += 40;
                if (matchV2) score += 40;
            }
        }
        // Rule 4: dark ratio
        int dark = 0;
        for (int r = 0; r < size; r++) for (int c = 0; c < size; c++) if (m[r][c]) dark++;
        int total = size * size;
        int k = Math.abs(dark * 100 - total * 50) / (total * 5);
        score += k * 10;
        return score;
    }

    private static byte[] rsRemainder(byte[] data, int ecLen) {
        // Build generator polynomial of degree ecLen with leading coeff 1
        int[] poly = new int[ecLen + 1];
        poly[0] = 1;
        int deg = 0;
        for (int i = 0; i < ecLen; i++) {
            // multiply poly (deg+1 coeffs, poly[0] is highest degree) by (x + alpha^i)
            int root = EXP[i];
            for (int j = deg + 1; j >= 1; j--) {
                poly[j] = poly[j] ^ gfMul(poly[j - 1], root);
            }
            deg++;
        }
        // poly[0] should be 1 (leading x^ecLen), poly[1..ecLen] are generator coeffs high→low

        byte[] rem = new byte[ecLen];
        for (byte b : data) {
            int factor = (b & 0xFF) ^ (rem[0] & 0xFF);
            System.arraycopy(rem, 1, rem, 0, ecLen - 1);
            rem[ecLen - 1] = 0;
            for (int j = 0; j < ecLen; j++) {
                rem[j] = (byte) ((rem[j] & 0xFF) ^ gfMul(poly[j + 1], factor));
            }
        }
        return rem;
    }

    private static int gfMul(int a, int b) {
        if (a == 0 || b == 0) return 0;
        return EXP[LOG[a] + LOG[b]];
    }

    /** Render QR code bitmap with quiet zone. */
    public static Bitmap toBitmap(String text, int sizePx, int fgColor, int bgColor, int quietModules) {
        boolean[][] m = encode(text);
        if (m == null) return null;
        int n = m.length;
        int total = n + quietModules * 2;
        int scale = Math.max(1, sizePx / total);
        int dim = scale * total;
        Bitmap bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(bgColor);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(fgColor);
        float rad = scale * 0.18f;
        for (int r = 0; r < n; r++) {
            for (int col = 0; col < n; col++) {
                if (m[r][col]) {
                    float l = (quietModules + col) * scale;
                    float t = (quietModules + r) * scale;
                    c.drawRoundRect(new RectF(l, t, l + scale, t + scale), rad, rad, p);
                }
            }
        }
        return bmp;
    }

    /** Expose matrix for testing harness. */
    public static String matrixToString(boolean[][] m) {
        StringBuilder sb = new StringBuilder();
        for (boolean[] row : m) {
            for (boolean b : row) sb.append(b ? '1' : '0');
            sb.append('\n');
        }
        return sb.toString();
    }

    private static class BitBuf {
        int[] data = new int[256];
        int len = 0;
        void append(int val, int bits) {
            for (int i = bits - 1; i >= 0; i--) {
                if (len >= data.length) {
                    int[] n = new int[data.length * 2];
                    System.arraycopy(data, 0, n, 0, data.length);
                    data = n;
                }
                data[len++] = (val >>> i) & 1;
            }
        }
        boolean bit(int i) { return data[i] != 0; }
    }
}
