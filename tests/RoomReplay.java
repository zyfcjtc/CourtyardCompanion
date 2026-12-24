package dev.y700.duallab;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/** Optional offline replay. Only public test code is included, never the private images. */
final class RoomReplay {
    private static int checks;

    private static int[][] strips(File screenshot) throws Exception {
        BufferedImage image = ImageIO.read(screenshot);
        if (image == null || image.getWidth() != 3040 || image.getHeight() != 1904) {
            throw new IllegalArgumentException("Unexpected capture layout: " + screenshot.getName());
        }
        int[][] rows = new int[4][];
        for (int side = 0; side < 2; side++) {
            int left = 34 + side * 1496;
            BufferedImage panel = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = panel.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(image, 0, 0, 1280, 720, left, 645, left + 1476, 1475, null);
            } finally {
                g.dispose();
            }
            for (int seat = 0; seat < 2; seat++) {
                rows[side * 2 + seat] = panel.getRGB(60 + seat * 437, 92, 220, 64, null, 0, 220);
            }
        }
        return rows;
    }

    private static void check(boolean ok, String label) {
        checks++;
        if (!ok) throw new AssertionError(label);
    }

    private static boolean populated(String fixture) {
        return "room.png".equals(fixture) || "unlock.png".equals(fixture);
    }

    private static void checkRenewals(File captureRoot) throws Exception {
        String[] joined = {
            "soul30/manualThreeJoined", "soul30/manualThreeR2Joined",
            "v093/run/r3renew-5", "v093/run/r3end-1", "v093/run/r4end-1", "v093/run/r5end-1"
        };
        String[] waiting = {
            "soul30/manualThreeRoom", "soul30/manualThreeR1RoomCheck", "soul30/manualThreeR2After",
            "soul30/manualThreeR3After", "soul30/manualThreeR3ExitPrompts", "v093/run/r3renew-4"
        };
        for (String name : joined) {
            File path = new File(captureRoot, name + ".png");
            if (!path.isFile()) continue;
            int[][] p = strips(path);
            check(RoomProof.matches(p[0], p[1], p[2], p[3]), name + " reciprocal");
            check(RoomProof.matches(p[2], p[3], p[0], p[1]), name + " reverse");
            check(!RoomProof.matches(p[0], p[1], p[0], p[1]), name + " same side");
            check(!RoomProof.matches(p[0], p[1], p[2], p[1]), name + " wrong peer");
            // Keep the correct text in both views but replace the second view's peer portrait.
            int[] changed = p[3].clone();
            for (int row = 14; row < 51; row++) {
                System.arraycopy(p[2], row * 220 + 19, changed, row * 220 + 19, 36);
            }
            check(!RoomProof.matches(p[0], p[1], p[2], changed), name + " changed portrait");
        }
        for (String name : waiting) {
            File path = new File(captureRoot, name + ".png");
            if (!path.isFile()) continue;
            int[][] p = strips(path);
            check(!RoomProof.matches(p[0], p[1], p[2], p[3]), name + " incomplete pair");
        }
    }

    private static int[][] nativeStrips(File folder, String name) throws Exception {
        int[][] rows = new int[4][];
        for (int i = 0; i < 2; i++) {
            BufferedImage panel = ImageIO.read(new File(folder, name + i + ".png"));
            if (panel == null || panel.getWidth() != 1280 || panel.getHeight() != 720) {
                throw new IllegalArgumentException("Unexpected native capture dimensions");
            }
            rows[2 * i] = panel.getRGB(60, 92, 220, 64, null, 0, 220);
            rows[2 * i + 1] = panel.getRGB(497, 92, 220, 64, null, 0, 220);
        }
        return rows;
    }

    private static void checkNative(File folder) throws Exception {
        int[][] p = nativeStrips(folder, "room");
        check(RoomProof.matches(p[0], p[1], p[2], p[3]), "native pair");
        check(RoomProof.matches(p[2], p[3], p[0], p[1]), "native reverse");
        check(!RoomProof.matches(p[0], p[1], p[0], p[1]), "native same left");
        check(!RoomProof.matches(p[2], p[3], p[2], p[3]), "native same right");
        check(!RoomProof.matches(p[0], p[1], p[2], p[1]), "native unrelated other");
        int[] wrongFace = p[3].clone();
        for (int row = 14; row < 51; row++) {
            System.arraycopy(p[1], row * 220 + 19, wrongFace, row * 220 + 19, 36);
        }
        check(!RoomProof.matches(p[0], p[1], p[2], wrongFace), "native avatar mismatch");
        if (new File(folder, "repeatRoom0.png").isFile()) {
            int[][] repeat = nativeStrips(folder, "repeatRoom");
            for (int seat : new int[]{1, 3}) {
                check(RoomProof.unchangedSeat(p[seat], repeat[seat]), "returning teammate " + seat);
                check(!RoomProof.unchangedSeat(p[seat], repeat[4-seat]), "swapped teammate " + seat);
            }
            check(RoomProof.matches(repeat[0], repeat[1], repeat[2], repeat[3]), "repeat pair");
            check(RoomProof.matches(repeat[2], repeat[3], repeat[0], repeat[1]), "repeat reverse");
            check(!RoomProof.matches(repeat[0], repeat[1], p[0], p[1]), "repeat duplicate left");
            check(!RoomProof.matches(repeat[2], repeat[3], p[2], p[3]), "repeat duplicate right");
        }
        for (String name : new String[]{"pre", "pending"}) {
            if (!new File(folder, name + "0.png").isFile()) continue;
            int[][] q = nativeStrips(folder, name);
            check(!RoomProof.matches(q[0], q[1], q[2], q[3]), "native " + name);
            check(!RoomProof.matches(p[0], p[1], q[2], q[3]), "native stale right " + name);
            check(!RoomProof.matches(q[0], q[1], p[2], p[3]), "native stale left " + name);
        }
        System.out.println("Native capture checks passed");
    }

    public static void main(String[] args) throws Exception {
        File nativeDir = new File(args.length > 1 ? args[1] : "out/v07");
        if (args.length > 1 || new File(nativeDir, "room0.png").isFile()) checkNative(nativeDir);
        File dir = new File(args.length == 0 ? "out/fixtures" : args[0]);
        checkRenewals(dir.getAbsoluteFile().getParentFile());
        Map<String,int[][]> samples = new LinkedHashMap<>();
        String[] fixtures = {
            "room", "unlock", "empty", "invite07", "empty07", "accept07", "selected07",
            "duo", "eleven", "gear", "geared", "home", "list", "map", "nine", "prebattle",
            "preset", "private", "ready", "repeat", "short", "team", "team2", "ten",
            "thirteen", "treasure", "twelve", "win"
        };
        for (String name : fixtures) {
            File path = new File(dir, name + ".png");
            if (!path.isFile() && samples.size() >= 4) continue;
            samples.put(path.getName(), strips(path));
        }
        for (String l : samples.keySet()) {
            int[][] left = samples.get(l);
            for (String r : samples.keySet()) {
                int[][] right = samples.get(r);
                boolean expected = populated(l) && populated(r);
                check(RoomProof.matches(left[0], left[1], right[2], right[3]) == expected, l + " / " + r);
                check(RoomProof.matches(right[2], right[3], left[0], left[1]) == expected, r + " / " + l);
                check(!RoomProof.matches(left[0], left[1], right[0], right[1]), "two left panels");
                check(!RoomProof.matches(left[2], left[3], right[2], right[3]), "two right panels");
            }
            if (!populated(l)) continue;
            int[] changed = left[1].clone();
            for (int row = 24; row < 43; row++) {
                Arrays.fill(changed, row * 220 + 135, row * 220 + 139, 0xff303030);
            }
            check(!RoomProof.matches(left[0], changed, left[2], left[3]), "occluded suffix");
            int[] changedFace = left[1].clone();
            for (int row = 16; row < 48; row++) {
                System.arraycopy(left[0], row * 220 + 23, changedFace, row * 220 + 23, 28);
            }
            check(!RoomProof.matches(left[0], changedFace, left[2], left[3]), "wrong face");
        }
        System.out.println(samples.size() + " captures, " + checks + " room replay checks passed");
    }
}
