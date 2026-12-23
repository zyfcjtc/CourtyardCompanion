package dev.y700.duallab;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

/** Fixed, anonymous entry controls only. A page match never establishes account identity. */
public final class EntryAnchors {
    static final int MAGIC = 0x45414e01; // EAN, layout version 1

    // This is also the complete allowlist of crops used by the offline calibrator.
    // Keep the personalized server, role, portrait and welcome areas out of the pack.
    enum Control {
        CHOOSE("picker", 597, 193, 86, 30),
        MAIN("picker", 464, 333, 36, 33),
        CLONE("picker", 734, 333, 36, 33),
        SCAN("title", 1207, 149, 38, 39),
        ENTER_LEFT("title", 556, 588, 30, 22),
        ENTER_RIGHT("title", 675, 575, 42, 42),
        EXISTING("region", 234, 146, 102, 30),
        AREA("region", 531, 39, 213, 56),
        BACK("role", 24, 33, 54, 54),
        FOOT("role", 754, 671, 36, 28),
        CHECK("role", 330, 272, 54, 41),
        MOVIE_SCAN("movie", 1120, 156, 50, 46),
        MOVIE_CENTER("movie", 1110, 113, 74, 21);

        final String source;
        final int x, y, w, h;

        Control(String source, int x, int y, int w, int h) {
            this.source = source;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        EntryPatch capture(ByteBuffer frame) {
            return EntryPatch.from(frame, x, y, w, h);
        }
    }

    private final EntryPatch[] controls = new EntryPatch[Control.values().length];

    /** The caller owns the stream. Truncated, misplaced or corrupt patches fail closed. */
    public EntryAnchors(InputStream stream) throws IOException {
        if (stream == null) throw new IOException("缺少入口标识数据");
        DataInputStream in = new DataInputStream(stream);
        if (in.readInt() != MAGIC) throw new IOException("入口标识版本不符");
        for (Control c : Control.values()) {
            byte[] data = new byte[16 + c.w * c.h]; // EntryPatch v1, fixed length with CRC
            in.readFully(data);
            EntryPatch patch;
            try {
                patch = EntryPatch.decode(data);
            } catch (IllegalArgumentException ex) {
                throw new IOException("入口标识损坏 " + c, ex);
            }
            if (patch.x != c.x || patch.y != c.y || patch.w != c.w || patch.h != c.h) {
                throw new IOException("入口标识位置不符 " + c);
            }
            controls[c.ordinal()] = patch;
        }
        if (in.read() != -1) throw new IOException("入口标识包含多余数据");
    }

    private boolean has(ByteBuffer frame, Control c) {
        return controls[c.ordinal()].matches(frame);
    }

    public boolean picker(ByteBuffer frame) {
        return has(frame, Control.CHOOSE) && has(frame, Control.MAIN) && has(frame, Control.CLONE);
    }

    public boolean title(ByteBuffer frame) {
        // The middle of this label pulsates. Use the ends, outside the glow.
        return has(frame, Control.SCAN)
                && pulse(frame, Control.ENTER_LEFT, .78) && pulse(frame, Control.ENTER_RIGHT, .82);
    }

    // The gold divider and switch are already visible during loading. They
    // locate the strip but do not establish that the game populated its label.
    public boolean serverReady(ByteBuffer frame) {
        return readServer(frame, null);
    }

    private static boolean goldOnDark(ByteBuffer frame, int left, int right, int minimum) {
        int gold = 0, dark = 0, total = 0;
        for (int y = 512; y < 539; y += 2) {
            for (int x = left; x < right; x += 2) {
                int pos = 4 * (x + (719 - y) * 1280);
                int r = frame.get(pos) & 255, g = frame.get(pos + 1) & 255, b = frame.get(pos + 2) & 255;
                if (r > 110 && r < 212 && r - g > 10 && g - b > 12 && b < 125) gold++;
                if (g < 100) dark++;
                total++;
            }
        }
        return gold >= minimum && dark * 2 > total;
    }

    private static final int SERVER_W = 137, SERVER_H = 27;
    private static boolean readServer(ByteBuffer frame, long[] bits) {
        if (frame == null || frame.limit() != 1280 * 720 * 4) return false;
        if (!goldOnDark(frame, 680, 702, 20) || !goldOnDark(frame, 726, 778, 40)) return false;
        if (bits != null) java.util.Arrays.fill(bits, 0);
        int light = 0, edges = 0, rows = 0;
        long columns = 0;
        for (int y = 0; y < SERVER_H; y++) {
            int strokes = 0;
            for (int x = 0; x < SERVER_W; x++) {
                int pos = 4 * (526 + x + (719 - 512 - y) * 1280);
                int r = frame.get(pos) & 255, g = frame.get(pos + 1) & 255, b = frame.get(pos + 2) & 255;
                if (r < 145 || g < 148 || b < 128 || Math.abs(g - r) > 34 || Math.abs(g - b) > 30) continue;
                light++;
                strokes++;
                columns |= 1L << (x / 4);
                if ((frame.get(pos - 11) & 255) < 93 || (frame.get(pos + 13) & 255) < 93) edges++;
                int bit = y * SERVER_W + x;
                if (bits != null) bits[bit / 64] |= 1L << (bit % 64);
            }
            if (strokes >= 4) rows++;
        }
        return light >= 140 && light <= 1150 && edges >= 64 && rows >= 14 && Long.bitCount(columns) >= 8;
    }

    static boolean enterPoint(int x, int y) {
        return x >= 560 && x <= 720 && y >= 574 && y <= 616;
    }

    // Each instance owns its observations for this run. A changing label, a
    // missing frame or a long gap resets the wait, even if ENTER still matches.
    static final class ServerLabel {
        private final long[] reference = new long[(SERVER_W * SERVER_H + 63) / 64];
        private final long[] sample = new long[reference.length];
        private long since, last = -1;
        private int x, y;

        void reset() { last = -1; }

        // Even a manually learned crop must resolve to the enter button, never
        // to the nearby switch control or a different part of the title page.
        boolean learned(ByteBuffer frame, int[] hit, long now) {
            if (hit == null || hit.length < 2 || !enterPoint(hit[0],hit[1])) {
                reset();
                return false;
            }
            if (Math.abs(hit[0] - x) > 3 || Math.abs(hit[1] - y) > 3) reset();
            x = hit[0];
            y = hit[1];
            return observe(frame, now);
        }

        boolean observe(ByteBuffer frame, long now) {
            if (!readServer(frame, sample)) {
                reset();
                return false;
            }
            int changed = 0, ink = 0;
            for (int i = 0; i < reference.length; i++) {
                changed += Long.bitCount(reference[i] ^ sample[i]);
                ink += Long.bitCount(reference[i]);
            }
            if (last < 0 || now <= last || now - last > 1500 || changed * 8 > ink) {
                System.arraycopy(sample, 0, reference, 0, sample.length);
                since = now;
            }
            last = now;
            return now - since >= 680;
        }
    }

    private boolean pulse(ByteBuffer frame, Control c, double floor) {
        EntryPatch glyph = controls[c.ordinal()];
        return glyph.score(frame, 0, 0) >= floor || glyph.matches(frame);
    }

    /** Require the existing-roles tab to be active. Other server lists are unsupported. */
    public boolean region(ByteBuffer frame) {
        return has(frame, Control.EXISTING) && has(frame, Control.AREA);
    }

    /** Only a single, visible checkmark can authorize accepting the game's default. */
    public int defaultRole(ByteBuffer frame) {
        return role(frame) ? uniqueCheckedRow(frame) : -1;
    }

    // The caller must first establish the page (footer patch or visible prompt).
    int uniqueCheckedRow(ByteBuffer frame) {
        int found = -1;
        for (int row = 0; row < 4; row++) {
            if (!marked(frame, row)) continue;
            if (found >= 0) return -1;
            found = row;
        }
        return found;
    }

    public boolean role(ByteBuffer frame) {
        return has(frame, Control.FOOT) && roleBack(frame);
    }

    boolean roleBack(ByteBuffer frame) {
        return has(frame, Control.BACK);
    }

    /** Only the opening phase with both upper-right controls visible. */
    public boolean movie(ByteBuffer frame) {
        return has(frame, Control.MOVIE_CENTER) && has(frame, Control.MOVIE_SCAN);
    }

    /**
     * Zero-based, fully visible rows only. The checkmark sits on translucent artwork
     * that varies by row. Compare its gold silhouette and the independent left rim.
     */
    public boolean selected(ByteBuffer frame, int row) {
        return row >= 0 && row <= 3 && role(frame) && marked(frame, row);
    }

    private boolean marked(ByteBuffer frame, int row) {
        int shift = 123 * (row - 1); // calibration frame has the second row selected
        int rim = 0;
        for (int y = 260; y <= 316; y += 4) {
            if (gold(frame, 8, y + shift) || gold(frame, 9, y + shift)
                    || gold(frame, 10, y + shift)) rim++;
        }
        if (rim < 12) return false;
        EntryPatch tick = controls[Control.CHECK.ordinal()];
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                int area = 0, hit = 0, stray = 0;
                for (int i = 0; i < tick.gray.length; i++) {
                    boolean bright = gold(frame, tick.x + dx + i % tick.w, tick.y + shift + dy + i / tick.w);
                    if ((tick.gray[i] & 255) >= 216) {
                        area++;
                        if (bright) hit++;
                    } else if (bright) {
                        stray++;
                    }
                }
                if (area >= 150 && hit * 5 >= area * 4 && stray * 5 <= tick.gray.length - area) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean gold(ByteBuffer frame, int x, int y) {
        int i = ((719 - y) * 1280 + x) * 4;
        int r = frame.get(i) & 255, g = frame.get(i + 1) & 255, b = frame.get(i + 2) & 255;
        return r >= 230 && g >= 205 && b >= 140 && r - b >= 12;
    }
}
