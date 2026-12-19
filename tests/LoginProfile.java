package dev.y700.duallab;

import java.nio.ByteBuffer;
import java.util.Arrays;

/** Local visual confirmation for the game's two lists. The caller must verify the page first. */
final class LoginProfile {
    private static final int FRAME = 1280 * 720 * 4;
    private static final int CARD_W = 254, CARD_H = 52, ROW_W = 208, ROW_H = 36;

    private static int x(boolean roles, int i) { return roles ? 115 : 456 + 334 * i; }
    private static int y(boolean roles, int i) { return roles ? 127 + 123 * i : 144; }
    private static int count(boolean roles) { return roles ? 4 : 2; }
    private static int offset(int x, int y) { return ((719 - y) * 1280 + x) * 4; }

    private static int gray(ByteBuffer data, int x, int y) {
        int p = offset(x, y);
        return (77 * (data.get(p) & 255) + 150 * (data.get(p + 1) & 255)
                + 29 * (data.get(p + 2) & 255) + 128) >>> 8;
    }

    /** Stack the server and nickname strips. Never copy the elapsed time or level digits. */
    private static boolean card(ByteBuffer data, int left, byte[] pixels) {
        Arrays.fill(pixels, 0, CARD_W * 30, (byte)180);
        int ink = 0, paper = 0;
        for (int row = 0; row < 30; row++) {
            for (int col = 64; col < CARD_W; col++) {
                int p = gray(data, left + col, 144 + row);
                if (p < 98) ink++;
                if (p > 146) paper++;
                pixels[row * CARD_W + col] = (byte)Math.min(180, p);
            }
        }
        if (ink < 48 || paper < 3500) return false;
        // The level diamond moves horizontally with the width of the name.
        int badge = -1;
        for (int col = 0; col < 136; col++) {
            for (int row = 225; row < 241; row++) {
                if (gray(data, left + col, row) < 52) { badge = col; break; }
            }
        }
        if (badge < 0) return false;
        int lights = 0, background = 0;
        for (int row = 0; row < 22; row++) {
            for (int col = 0; col < CARD_W; col++) {
                int p = gray(data, left + col, 221 + row);
                if (p >= 90 && p < 165) background++;
                if (col < badge + 5 || p < 150) p = 114;
                if (p > 204) lights++;
                pixels[(30 + row) * CARD_W + col] = (byte)p;
            }
        }
        return lights >= 28 && background >= 3500;
    }

    /** Keep the outlined lettering independent of avatar, level and selected-row background. */
    private static boolean role(ByteBuffer data, int top, byte[] pixels) {
        int edges = 0, lights = 0;
        for (int row = 0; row < ROW_H; row++) {
            for (int col = 0; col < ROW_W; col++) {
                int sx = 115 + col, sy = top + row, p = offset(sx, sy);
                int r = data.get(p) & 255, g = data.get(p + 1) & 255, b = data.get(p + 2) & 255;
                int tone = 135;
                if (r >= 43 && r <= 77 && g >= 48 && g <= 81 && b >= 63 && b <= 105
                        && b - r >= 15 && b - g >= 11) {
                    tone = 52;
                    if (gray(data, sx - 3, sy) > 200 || gray(data, sx + 3, sy) > 200) edges++;
                } else if (Math.min(r, Math.min(g,b)) > 203 && Math.abs(r - b) < 28) {
                    tone = 236;
                    lights++;
                }
                pixels[row * ROW_W + col] = (byte)tone;
            }
        }
        return edges >= 18 && lights >= 24;
    }

    private static boolean label(ByteBuffer frame, boolean roles, int i, byte[] pixels) {
        return roles ? role(frame, y(true, i), pixels) : card(frame, x(false, i), pixels);
    }

    static EntryPatch read(ByteBuffer frame, boolean roles, int index) {
        if (frame == null || frame.limit() != FRAME || index < 0 || index >= count(roles)) return null;
        int w = roles ? ROW_W : CARD_W, h = roles ? ROW_H : CARD_H;
        byte[] pixels = EntryPatch.scratch(w * h);
        try {
            if (!label(frame, roles, index, pixels)) return null;
            return EntryPatch.fromGray(x(roles, index), y(roles, index), w, h, pixels);
        } catch (IllegalArgumentException blank) {
            return null;
        } finally {
            Arrays.fill(pixels, 0, w * h, (byte)0);
        }
    }

    // Compare ink locally. The unchanged server line or a long common prefix must
    // never hide a changed glyph at the end of the nickname.
    private static int compare(EntryPatch ref, byte[] pixels) {
        int changed = 0, total = 0, size = ref.w * ref.h;
        for (int n = 0; n < size; n++) {
            int diff = Math.abs(ref.sampleAt(n) - (pixels[n] & 255));
            total += diff;
            if (diff > 60 && ++changed > 30) return 0;
        }
        if (total > 6 * size) return 0;
        return changed <= 5 && total <= 3 * size ? 2 : 1;
    }

    static int find(ByteBuffer frame, boolean roles, EntryPatch ref) {
        if (frame == null || frame.limit() != FRAME || ref == null
                || ref.w != (roles ? ROW_W : CARD_W) || ref.h != (roles ? ROW_H : CARD_H)) return -1;
        byte[] pixels = EntryPatch.scratch(ref.w * ref.h);
        int result = -1;
        try {
            for (int i = 0; i < count(roles); i++) {
                if (!label(frame, roles, i, pixels)) continue;
                int match = compare(ref, pixels);
                if (match == 0) continue;
                if (match == 1 || result >= 0) return -1;
                result = i;
            }
            return result;
        } finally {
            Arrays.fill(pixels, 0, ref.w * ref.h, (byte)0);
        }
    }
}
