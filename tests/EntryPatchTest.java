package dev.y700.duallab;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;

public final class EntryPatchTest {
    private static final int X = 460, Y = 500, W = 168, H = 36;
    private static final ByteBuffer FRAME = ByteBuffer.allocateDirect(1280 * 720 * 4);
    private static int checks;

    private static void check(boolean accepted, String message) {
        if (!accepted) throw new AssertionError(message);
        checks++;
    }

    private static void rejects(Runnable attempt, String message) {
        try {
            attempt.run();
            throw new AssertionError(message);
        } catch (IllegalArgumentException expected) {
            checks++;
        }
    }

    private static void pixel(int x, int y, int r, int g, int b) {
        int offset = ((719 - y) * 1280 + x) * 4;
        FRAME.put(offset, (byte)r).put(offset + 1, (byte)g).put(offset + 2, (byte)b)
                .put(offset + 3, (byte)255);
    }

    private static void gray(int x, int y, int p) {
        pixel(x, y, p, p, p);
    }

    private static void fill(int x, int y, int w, int h, int p) {
        for (int j = 0; j < h; j++)
            for (int i = 0; i < w; i++) gray(x + i, y + j, p);
    }

    // Multiple glyph-like groups and a textured icon. No device captures are embedded.
    private static void draw(int x, int y, int w, int h, int shift, int noise) {
        Random random = new Random(1357);
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                boolean ink = i < 14 ? (i * 3 + j * 5) % 17 < 6 :
                        i % 21 < 16 && j > 4 && j < h - 4 && (j % 8 < 2 || i % 7 < 2 || i % 21 == j - 7);
                int p = (ink ? 198 : 42) + shift + random.nextInt(2 * noise + 1) - noise;
                gray(x + i, y + j, p);
            }
        }
    }

    private static byte[] crc(byte[] bytes) {
        CRC32 c = new CRC32();
        c.update(bytes, 0, bytes.length - 4);
        ByteBuffer.wrap(bytes).putInt(bytes.length - 4, (int)c.getValue());
        return bytes;
    }

    private static ByteBuffer png(String path) throws Exception {
        BufferedImage input = ImageIO.read(new File(path));
        if (input == null || input.getWidth() != 1280 || input.getHeight() != 720) {
            throw new IllegalArgumentException("Expected a 1280x720 PNG");
        }
        ByteBuffer pixels = ByteBuffer.allocate(1280 * 720 * 4);
        for (int row = 719; row >= 0; row--) {
            for (int col = 0; col < 1280; col++) {
                int p = input.getRGB(col, row);
                pixels.put((byte)(p >> 16)).put((byte)(p >> 8)).put((byte)p).put((byte)(p >>> 24));
            }
        }
        pixels.flip();
        return pixels;
    }

    // Optional: EntryPatchTest reference.png candidate.png x y w h [true|false]
    private static void replay(String[] args) throws Exception {
        if (args.length < 6 || args.length > 7) throw new IllegalArgumentException("reference candidate x y w h [expected]");
        EntryPatch patch = EntryPatch.from(png(args[0]), Integer.parseInt(args[2]), Integer.parseInt(args[3]),
                Integer.parseInt(args[4]), Integer.parseInt(args[5]));
        ByteBuffer candidate = png(args[1]);
        double score = patch.score(candidate, 0, 0);
        boolean match = patch.matches(candidate);
        System.out.println("Original location score " + score + ", within two pixels " + match);
        if (args.length == 7) check(match == Boolean.parseBoolean(args[6]), "wrong replay result");
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0) {
            replay(args);
            return;
        }
        rejects(() -> EntryPatch.from(null, X, Y, W, H), "null frame");
        rejects(() -> EntryPatch.from(ByteBuffer.allocate(30), X, Y, W, H), "short frame");
        rejects(() -> EntryPatch.from(FRAME, X, Y, W, H), "flat");
        for (int i = 0; i < W; i++)
            for (int j = 0; j < H; j++) gray(X + i, Y + j, i + j);
        rejects(() -> EntryPatch.from(FRAME, X, Y, W, H), "flat gradient");
        for (int i = 0; i < W; i += 2) fill(X + i, Y, 1, H, 248);
        rejects(() -> EntryPatch.from(FRAME, X, Y, W, H), "one-direction stripes");
        draw(X, Y, W, H, 0, 0);
        FRAME.position(657);
        ByteBuffer readOnly = FRAME.asReadOnlyBuffer();
        EntryPatch patch = EntryPatch.from(readOnly, X, Y, W, H);
        check(patch.x == X && patch.y == Y && patch.w == W && patch.h == H, "dimensions");
        check(patch.gray.length == W * H && (patch.gray[0] & 255) == 198, "top left origin");
        check(patch.matches(readOnly) && patch.score(readOnly, 0, 0) > .999999, "self");
        check(readOnly.position() == 657, "preserve input");
        check(!patch.matches(null) && patch.score(null, 0, 0) == 0, "absent frame");
        check(!patch.matches(ByteBuffer.allocate(3)), "wrong size");
        check(patch.score(FRAME, Integer.MIN_VALUE, 0) == 0, "negative overflow");
        check(patch.score(FRAME, 0, Integer.MAX_VALUE) == 0, "positive overflow");
        for (int[] bad : new int[][]{{-1,Y,W,H},{X,-1,W,H},{1280-W+1,Y,W,H},{X,720-H+1,W,H},
                {Integer.MAX_VALUE,Y,W,H},{X,Integer.MAX_VALUE,W,H},{X,Y,15,H},{X,Y,W,11},
                {X,Y,421,H},{X,Y,W,161},{X,Y,0,-1},{X,Y,Integer.MAX_VALUE,H}}) {
            rejects(() -> EntryPatch.from(FRAME, bad[0], bad[1], bad[2], bad[3]), "invalid bounds");
        }

        byte[] encoded = patch.encode();
        check(encoded.length == W * H + 16, "only crop is serialized");
        EntryPatch roundtrip = EntryPatch.decode(encoded);
        check(roundtrip.matches(FRAME) && Arrays.equals(roundtrip.gray, patch.gray), "decoded image");
        Arrays.fill(roundtrip.gray, (byte)0);
        check(roundtrip.matches(FRAME) && Arrays.equals(roundtrip.encode(), encoded), "preview isolation");
        rejects(() -> EntryPatch.decode(null), "absent file");
        rejects(() -> EntryPatch.decode(new byte[15]), "truncated header");
        rejects(() -> EntryPatch.decode(new byte[420 * 160 + 17]), "oversized file");
        byte[] corrupted = encoded.clone();
        corrupted[27] ^= 64;
        rejects(() -> EntryPatch.decode(corrupted), "checksum");
        byte[] version = encoded.clone();
        version[3]--;
        rejects(() -> EntryPatch.decode(crc(version)), "bad format version");
        byte[] geometry = encoded.clone();
        ByteBuffer.wrap(geometry).putShort(4, (short)-1);
        rejects(() -> EntryPatch.decode(crc(geometry)), "invalid coordinates");
        byte[] resized = encoded.clone();
        ByteBuffer.wrap(resized).putShort(8, (short)(W - 1));
        rejects(() -> EntryPatch.decode(crc(resized)), "invalid payload size");
        byte[] empty = encoded.clone();
        Arrays.fill(empty, 12, empty.length - 4, (byte)0);
        rejects(() -> EntryPatch.decode(crc(empty)), "empty payload");

        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                fill(X - 4, Y - 4, W + 8, H + 8, 21);
                draw(X + dx, Y + dy, W, H, 10, 12);
                check(patch.matches(FRAME), "two pixel search");
                check(patch.score(FRAME, dx, dy) >= EntryPatch.MATCH_SCORE, "offset score");
            }
        }
        draw(X + 3, Y, W, H, 0, 0);
        check(!patch.matches(FRAME) && patch.score(FRAME, 3, 0) > .999999, "search boundary");
        draw(X, Y, W, H, 0, 0);
        for (int col = X + 16; col < X + W - 1; col += 9) {
            for (int row = Y + 4; row < Y + H - 4; row++) {
                int ix = (row - Y) * W + col - X;
                int p = patch.gray[ix] & 255;
                gray(col, row, (3 * p + (patch.gray[ix + 1] & 255)) / 4);
            }
        }
        check(patch.matches(FRAME), "light antialiasing");
        draw(X, Y, W, H, 0, 0);
        fill(X + 130, Y + 12, 12, 10, 64);
        check(!patch.matches(FRAME), "partial overlay");
        draw(X, Y, W, H, 0, 0);
        for (int j = 0; j < H; j++) {
            for (int i = 0; i < W; i++) gray(X + i, Y + j, (patch.gray[j * W + i] & 255) / 2);
        }
        check(!patch.matches(FRAME), "dimmed backdrop");
        fill(X, Y, W, H, 100);
        check(patch.score(FRAME, 0, 0) == 0 && !patch.matches(FRAME), "blank candidate");

        for (int[] r : new int[][]{{0,0,16,12},{1264,708,16,12},{860,560,420,160}}) {
            draw(r[0], r[1], r[2], r[3], 0, 0);
            EntryPatch edge = EntryPatch.from(FRAME, r[0], r[1], r[2], r[3]);
            check(edge.matches(FRAME) && EntryPatch.decode(edge.encode()).matches(FRAME), "extreme geometry");
            check(edge.score(FRAME, r[0] == 0 ? -1 : 1, 0) == 0, "invalid candidate position");
        }
        EntryPatch big = EntryPatch.from(FRAME, 860, 560, 420, 160);
        for (int row = 34; row < 46; row++) {
            for (int col = 375; col < 378; col++) {
                gray(860 + col, 560 + row, 255 - (big.gray[row * 420 + col] & 255));
            }
        }
        check(!big.matches(FRAME), "altered small glyph within large crop");
        draw(0, 0, 16, 12, 0, 0);
        pixel(0, 0, 255, 0, 0);
        pixel(1, 0, 0, 255, 0);
        pixel(2, 0, 0, 0, 255);
        EntryPatch rgb = EntryPatch.from(FRAME, 0, 0, 16, 12);
        check((rgb.gray[0] & 255) == 77 && (rgb.gray[1] & 255) == 149
                && (rgb.gray[2] & 255) == 29, "RGBA byte order");
        System.out.println(checks + " entry-patch checks passed");
    }
}
