package dev.y700.duallab;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.zip.CRC32;

/** A user-confirmed visual landmark. Never persists full frames or touches any UI. */
public final class EntryPatch {
    private static final int WIDTH = 1280, HEIGHT = 720, RADIUS = 2;
    private static final int MAGIC = 0x45505401, HEADER = 12, CHECKSUM = 4;
    public static final double MATCH_SCORE = .94;

    /** Top-left coordinates in a top-down image, regardless of GL's row order. */
    public final int x, y, w, h;
    /** Grayscale preview copy. Changing this array does not change the matcher. */
    public final byte[] gray;
    private final byte[] sample;
    private final long sum, variance;

    private EntryPatch(int x, int y, int w, int h, byte[] sample) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.sample = sample;
        long s = 0, squares = 0;
        int horizontal = 0, vertical = 0;
        for (int i = 0; i < sample.length; i++) {
            int p = sample[i] & 255;
            s += p;
            squares += p * p;
            if (i % w != 0 && Math.abs(p - (sample[i - 1] & 255)) >= 20) horizontal++;
            if (i >= w && Math.abs(p - (sample[i - w] & 255)) >= 20) vertical++;
        }
        int n = sample.length;
        sum = s;
        variance = n * squares - s * s;
        // Reject blank/low-contrast crops, gradients and plain horizontal/vertical edges.
        int minEdges = Math.max(5, n / 320);
        if (variance < 100L * n * n || horizontal < minEdges || vertical < minEdges) {
            throw new IllegalArgumentException("可辨认的细节不足，请框选清晰的文字或图标");
        }
        gray = sample.clone();
    }

    private static void checkArea(int x, int y, int w, int h) {
        if (w < 16 || w > 420 || h < 12 || h > 160 ||
                x < 0 || y < 0 || x > WIDTH - w || y > HEIGHT - h) {
            throw new IllegalArgumentException("请在画面内选取宽 16–420、高 12–160 像素的区域");
        }
    }

    // Each recognition thread reuses one crop, never a full frame. Its contents
    // are valid only until the next crop. Persistent samples always own a copy.
    private static final ThreadLocal<byte[]> WORK = new ThreadLocal<>();

    static byte[] scratch(int size) {
        byte[] pixels = WORK.get();
        if (pixels == null || pixels.length < size) {
            pixels = new byte[size];
            WORK.set(pixels);
        }
        return pixels;
    }

    static EntryPatch fromGray(int x, int y, int w, int h, byte[] pixels) {
        checkArea(x, y, w, h);
        if (pixels == null || pixels.length < w * h) throw new IllegalArgumentException("灰度小图尺寸无效");
        return new EntryPatch(x, y, w, h, Arrays.copyOf(pixels, w * h));
    }

    int sampleAt(int i) { return sample[i] & 255; }

    private static boolean valid(ByteBuffer rgba) {
        return rgba != null && rgba.limit() == WIDTH * HEIGHT * 4;
    }

    private static void crop(ByteBuffer rgba, int left, int top, int width, int height, byte[] pixels) {
        // Absolute buffer reads also work with read-only, direct, nonzero-position inputs.
        int dst = 0;
        for (int row = 0; row < height; row++) {
            int src = 4 * ((HEIGHT - 1 - top - row) * WIDTH + left);
            for (int col = 0; col < width; col++, src += 4) {
                int r = rgba.get(src) & 255, g = rgba.get(src + 1) & 255, b = rgba.get(src + 2) & 255;
                pixels[dst++] = (byte)((77 * r + 150 * g + 29 * b + 128) >>> 8);
            }
        }
    }

    public static EntryPatch from(ByteBuffer rgba, int x, int y, int w, int h) {
        if (!valid(rgba)) throw new IllegalArgumentException("需要 1280×720 RGBA 游戏画面");
        checkArea(x, y, w, h);
        byte[] pixels = new byte[w * h];
        crop(rgba, x, y, w, h, pixels);
        return new EntryPatch(x, y, w, h, pixels);
    }

    /** Score in [0,1] at a single offset. Invalid or out-of-frame candidates score zero. */
    public double score(ByteBuffer rgba, int dx, int dy) {
        if (!valid(rgba) || dx < -x || dy < -y || dx > WIDTH - w - x || dy > HEIGHT - h - y) return 0;
        byte[] pixels = scratch(w * h);
        try {
            crop(rgba, x + dx, y + dy, w, h, pixels);
            return compare(pixels, 0, w);
        } finally {
            Arrays.fill(pixels, 0, w * h, (byte)0);
        }
    }

    public boolean matches(ByteBuffer rgba) {
        if (!valid(rgba)) return false;
        int l = Math.min(x, RADIUS), t = Math.min(y, RADIUS);
        int r = Math.min(WIDTH - x - w, RADIUS), b = Math.min(HEIGHT - y - h, RADIUS);
        int stride = l + w + r, rows = t + h + b;
        byte[] patch = scratch(stride * rows);
        try {
            crop(rgba, x - l, y - t, stride, rows, patch);
            // Most calls have no displacement. Sample the GL buffer just once.
            if (compare(patch, t * stride + l, stride) >= MATCH_SCORE) return true;
            for (int dy = -t; dy <= b; dy++) {
                for (int dx = -l; dx <= r; dx++) {
                    if ((dx | dy) == 0) continue;
                    if (compare(patch, (t + dy) * stride + l + dx, stride) >= MATCH_SCORE) return true;
                }
            }
            return false;
        } finally {
            Arrays.fill(patch, 0, stride * rows, (byte)0);
        }
    }

    private double compare(byte[] image, int start, int stride) {
        long s = 0, squares = 0, product = 0;
        int i = 0, n = sample.length;
        for (int row = 0; row < h; row++) {
            int j = start + row * stride;
            for (int end = j + w; j < end; j++) {
                int q = image[j] & 255;
                s += q;
                squares += q * q;
                product += (sample[i++] & 255) * q;
            }
        }
        long var = n * squares - s * s, covariance = n * product - sum * s;
        if (var <= 0 || covariance <= 0) return 0;
        double correlation = covariance / Math.sqrt((double)variance * var);
        double gain = Math.sqrt((double)var / variance);
        int shift = (int)Math.round((double)(s - sum) / n);
        // Correlation alone would accept an identical dialog behind a dark overlay.
        double penalty = Math.max(0, Math.abs(shift) - 18) / 100.0
                + Math.max(0, Math.abs(gain - 1) - .17);
        double score = Math.min(1, correlation) - penalty;
        if (score < .70) return Math.max(0, score);

        // Large backgrounds can conceal a changed character or badge in the global
        // average. Bound the worst local mismatch, tolerating modest antialiasing
        // changes and isolated noisy pixels. No second full-frame allocation.
        int worst = 0;
        for (int top = 0; top < h; top += 8) {
            int endRow = Math.min(h, top + 8);
            for (int left = 0; left < w; left += 8) {
                int endCol = Math.min(w, left + 8), error = 0;
                for (int row = top; row < endRow; row++) {
                    int ref = row * w, dst = start + row * stride;
                    for (int col = left; col < endCol; col++) {
                        int delta = (image[dst + col] & 255) - (sample[ref + col] & 255) - shift;
                        int excess = Math.min(72, Math.max(0, Math.abs(delta) - 32));
                        error += excess * excess;
                    }
                }
                worst = Math.max(worst, error);
            }
        }
        return Math.max(0, score - Math.max(0, worst - 8000) / 130000.0);
    }

    private static int checksum(byte[] file) {
        CRC32 crc = new CRC32();
        crc.update(file, 0, file.length - CHECKSUM);
        return (int)crc.getValue();
    }

    public byte[] encode() {
        ByteBuffer file = ByteBuffer.allocate(HEADER + sample.length + CHECKSUM);
        file.putInt(MAGIC).putShort((short)x).putShort((short)y).putShort((short)w).putShort((short)h);
        file.put(sample);
        file.putInt(checksum(file.array()));
        return file.array();
    }

    public static EntryPatch decode(byte[] bytes) {
        if (bytes == null || bytes.length < HEADER + CHECKSUM || bytes.length > HEADER + 420 * 160 + CHECKSUM) {
            throw new IllegalArgumentException("入口图片长度无效");
        }
        ByteBuffer file = ByteBuffer.wrap(bytes);
        if (file.getInt() != MAGIC || file.getInt(bytes.length - CHECKSUM) != checksum(bytes)) {
            throw new IllegalArgumentException("入口图片版本不符或数据已损坏");
        }
        int x = file.getShort(), y = file.getShort(), w = file.getShort(), h = file.getShort();
        checkArea(x, y, w, h);
        if (bytes.length != HEADER + w * h + CHECKSUM) throw new IllegalArgumentException("入口图片尺寸不符");
        byte[] pixels = new byte[w * h];
        file.get(pixels);
        return new EntryPatch(x, y, w, h, pixels);
    }
}
