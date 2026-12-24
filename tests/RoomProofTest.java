package dev.y700.duallab;
import java.util.Arrays;
import java.util.Random;

final class RoomProofTest {
    private static int checks;

    private static void check(boolean ok, String label) {
        checks++;
        if (!ok) throw new AssertionError(label);
    }

    private static int[] blank() {
        int[] result = new int[220 * 64];
        Arrays.fill(result, 0xff242424);
        return result;
    }

    private static void patch(int[] data, int x, int y, int w, int h, int color) {
        for (int j = y; j < y + h; j++) {
            Arrays.fill(data, j * 220 + x, j * 220 + x + w, color);
        }
    }

    private static int[] player(int portrait, int name, int dx, int dy) {
        int[] result = blank();
        Random face = new Random(portrait);
        for (int j = 14; j < 50; j++) {
            for (int i = 20; i < 54; i++) {
                result[(j + dy) * 220 + i + dx] = 0xff000000 | (face.nextInt(256) * 0x010101);
            }
        }
        Random letters = new Random(name);
        for (int y = 23; y < 43; y += 2) {
            for (int x = 70; x < 166; x += 2) {
                if (letters.nextInt(4) == 0) patch(result, x + dx, y + dy, 2, 2, 0xffdcdcdc);
            }
        }
        return result;
    }

    public static void main(String[] args) {
        int[] a = player(1, 11, 0, 0), b = player(2, 22, 0, 0);
        int[] otherA = player(1, 11, 1, 0), otherB = player(2, 22, -1, 1);
        check(RoomProof.matches(a, otherB, b, otherA), "valid pair with offset");
        check(RoomProof.matches(b, otherA, a, otherB), "reverse roles");
        check(RoomProof.matches(a, b, b, a), "reciprocal identical crops");
        check(RoomProof.unchangedSeat(a, a), "same teammate on return");
        check(RoomProof.unchangedSeat(a, player(9, 11, 0, 0)), "portrait can animate on return");
        check(!RoomProof.unchangedSeat(a, b), "changed teammate on return");
        check(!RoomProof.unchangedSeat(a, blank()), "empty on return");
        check(!RoomProof.unchangedSeat(blank(), blank()), "no readable seat");
        check(!RoomProof.unchangedSeat(null, a), "missing reference");
        check(!RoomProof.unchangedSeat(a, new int[219 * 64]), "truncated return");
        int[] dimmed = a.clone();
        for (int i = 0; i < dimmed.length; i++) {
            dimmed[i] = 0xff000000 | ((a[i] & 255) * 65 / 100) * 0x010101;
        }
        check(!RoomProof.unchangedSeat(a, dimmed), "modal dims seat without hiding its strokes");
        check(!RoomProof.matches(a, otherB, a, otherB), "same screen twice");
        check(!RoomProof.matches(a, otherA, a, otherA), "single identity");
        check(!RoomProof.matches(a, otherB, b, otherB), "only one side matched");
        check(!RoomProof.matches(a, otherB, b, player(3,11,1,0)), "different teammate portrait");
        check(!RoomProof.matches(a, player(2,23,-1,1), b, otherA), "different teammate name");
        check(!RoomProof.matches(a, player(2,11,0,0), player(2,11,0,0), a), "ambiguous same name");
        check(!RoomProof.matches(a, blank(), blank(), otherA), "blank room");
        check(!RoomProof.matches(a, null, b, otherA), "missing slot");
        check(!RoomProof.matches(a, otherB, b, new int[219 * 64]), "truncated slot");
        check(!RoomProof.matches(a, otherB, b, new int[221 * 64]), "oversized slot");
        int[] noFace = b.clone();
        patch(noFace, 20, 12, 34, 40, 0xff222222);
        check(!RoomProof.matches(a, noFace, noFace, otherA), "no portrait");
        int[] noText = b.clone();
        patch(noText, 69, 21, 112, 24, 0xff222222);
        check(!RoomProof.matches(a, noText, noText, otherA), "no name");
        int[] impostor = b.clone();
        patch(impostor, 148, 31, 3, 7, 0xfffbfbfb);
        check(!RoomProof.matches(a, impostor, b, a), "one changed glyph");
        check(!RoomProof.unchangedSeat(b, impostor), "one changed glyph on return");
        impostor = b.clone();
        patch(impostor, 73, 28, 4, 13, 0xfffbfbfb);
        check(!RoomProof.matches(a, impostor, b, a), "changed prefix without badge");
        int[] covered = b.clone();
        patch(covered, 58, 28, 49, 29, 0xffe3e3e3);
        check(RoomProof.matches(a, otherB, covered, otherA), "one self badge");
        check(RoomProof.matches(covered, otherA, a, otherB), "badge with reversed roles");
        check(!RoomProof.matches(a, covered, b, otherA), "obstructed other player");
        check(!RoomProof.unchangedSeat(b, covered), "obstructed seat on return");
        int[] secondBadge = a.clone();
        patch(secondBadge, 58, 28, 49, 29, 0xffe3e3e3);
        check(!RoomProof.matches(secondBadge, otherB, covered, otherA), "two badges");
        int[] transparent = a.clone();
        for (int i = 0; i < transparent.length; i++) transparent[i] &= 0xffffff;
        check(!RoomProof.matches(transparent, b, b, transparent), "transparent pixels");
        check(!RoomProof.unchangedSeat(a, transparent), "transparent return");
        System.out.println(checks + " reciprocal room checks passed");
    }
}
