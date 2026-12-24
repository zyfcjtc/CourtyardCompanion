package dev.y700.duallab;

/**
 * Visual cross-check for the two populated positions in a cooperative room.
 * Both 220x64 ARGB strips must show the same pair in reverse order. This is
 * additional evidence, not a unique account ID or a substitute for the room gate.
 */
final class RoomProof {
    static final int WIDTH = 220, HEIGHT = 64;
    private static final int NAME_X = 69, NAME_END = 181, NAME_Y = 21, NAME_H = 24;
    private static final int NO_MATCH = Integer.MIN_VALUE;

    private RoomProof() {}

    // The other seat stays at the same coordinates during automatic re-entry.
    // Detect a changed or obscured strip without re-matching both players.
    // Ignore portraits, borders and the animated badge on the local seat.
    static boolean unchangedSeat(int[] first, int[] current) {
        if (!valid(first) || !valid(current)) return false;
        int changes = 0, ink = 0, originalLight = 0, returnLight = 0;
        for (int y = NAME_Y; y < NAME_Y + NAME_H; y++) {
            for (int x = NAME_X; x < NAME_END; x++) {
                int i = y * WIDTH + x;
                if ((first[i] >>> 24) < 240 || (current[i] >>> 24) < 240) return false;
                int a = luminance(first[i]), b = luminance(current[i]);
                if (a > 130) {
                    originalLight += a;
                    returnLight += b;
                    if (b > 130) ink++;
                }
                if (Math.abs(a - b) > 110 && ++changes > 6) return false;
            }
        }
        // A dialog can dim the whole room while leaving the text legible.
        return ink >= 42 && returnLight * 5 >= originalLight * 4;
    }

    static boolean matches(int[] firstSelf, int[] firstOther, int[] secondSelf, int[] secondOther) {
        if (!valid(firstSelf) || !valid(firstOther) || !valid(secondSelf) || !valid(secondOther)) {
            return false;
        }
        // Other-player strips must be readable in full. Reject mirrored copies,
        // equal display names and pairs too similar to distinguish confidently.
        if (covered(firstOther) || covered(secondOther)
                || bestOffset(firstOther, secondOther, NAME_X, NAME_Y,
                        NAME_END - NAME_X, NAME_H, .78) != NO_MATCH) {
            return false;
        }
        boolean firstBadge = covered(firstSelf), secondBadge = covered(secondSelf);
        if (firstBadge && secondBadge) return false;
        return reciprocal(firstSelf, secondOther, firstOther, firstBadge)
                && reciprocal(secondSelf, firstOther, secondOther, secondBadge);
    }

    private static boolean valid(int[] pixels) {
        return pixels != null && pixels.length == WIDTH * HEIGHT;
    }

    private static int luminance(int argb) {
        return (77 * ((argb >>> 16) & 255) + 150 * ((argb >>> 8) & 255)
                + 29 * (argb & 255)) >>> 8;
    }

    private static int bright(int[] p, int x, int y, int w, int h) {
        int total = 0;
        for (int row = y; row < y + h; row++) {
            for (int i = row * WIDTH + x, end = i + w; i < end; i++) {
                if (luminance(p[i]) > 170) total++;
            }
        }
        return total;
    }

    private static boolean covered(int[] p) {
        // An invitation badge can cover the start of one's own name. Only use
        // the suffix when the badge also extends into BOTH normally dark gaps.
        return bright(p, 58, 30, 10, 15) >= 110 && bright(p, 72, 45, 24, 11) >= 90;
    }

    private static boolean reciprocal(int[] self, int[] peer, int[] localOther, boolean badge) {
        // Compare the portrait interior separately. Its border can animate.
        if (bestOffset(self, peer, 23, 16, 28, 32, .79) == NO_MATCH) {
            // The portrait is sampled at fractional x positions in the two
            // seats. Raw frames preserve that aliasing while scaled previews
            // smooth it. Only retry plausible faces, with a stricter score.
            if (bestOffset(self, peer, 23, 16, 28, 32, .70) == NO_MATCH ||
                    bestOffset(self, peer, 23, 16, 28, 32, .84, true) == NO_MATCH) return false;
        }
        int x = badge ? NAME_X + 40 : NAME_X;
        int width = NAME_END - x;
        int offset = bestOffset(self, peer, x, NAME_Y, width, NAME_H, .87);
        if (offset == NO_MATCH) return false;
        if (badge && bestOffset(self, localOther, x, NAME_Y, width, NAME_H, .78) != NO_MATCH) {
            return false;
        }
        // One altered letter must not disappear into a high whole-name score.
        // Require strokes distributed over the remaining name, not just an icon.
        int ink = 0, occupied = 0;
        for (int left = x; left < NAME_END; left += 20) {
            int strokes = 0, different = 0;
            for (int row = NAME_Y; row < NAME_Y + NAME_H; row++) {
                int end = row * WIDTH + Math.min(left + 20, NAME_END);
                for (int i = row * WIDTH + left; i < end; i++) {
                    int a = luminance(self[i]), b = luminance(peer[i + offset]);
                    if (a > 130 && b > 130) strokes++;
                    if (Math.abs(a - b) > 110 && ++different > 6) return false;
                }
            }
            if (left < 165) {
                ink += strokes;
                if (strokes >= 10) occupied++;
            }
        }
        return ink >= 42 && occupied >= 2;
    }

    /** Luminance normalized cross-correlation over small pixel alignment errors. */
    private static int bestOffset(int[] a, int[] b, int x, int y, int w, int h, double threshold) {
        return bestOffset(a, b, x, y, w, h, threshold, false);
    }

    private static int portraitSample(int[] pixels, int i) {
        return (luminance(pixels[i-1]) + 2 * luminance(pixels[i]) + luminance(pixels[i+1])) >>> 2;
    }

    private static int bestOffset(int[] a, int[] b, int x, int y, int w, int h, double threshold,
                                  boolean smoothPortrait) {
        int n = w * h, found = NO_MATCH;
        double best = threshold;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                int offset = dy * WIDTH + dx;
                long sa = 0, sb = 0, aa = 0, bb = 0, ab = 0;
                for (int row = y; row < y + h; row++) {
                    for (int i = row * WIDTH + x, end = i + w; i < end; i++) {
                        int u = a[i], v = b[i + offset];
                        if ((u >>> 24) < 240 || (v >>> 24) < 240) return NO_MATCH;
                        int p = smoothPortrait ? portraitSample(a, i) : luminance(u);
                        int q = smoothPortrait ? portraitSample(b, i + offset) : luminance(v);
                        sa += p; sb += q; aa += p * p; bb += q * q; ab += p * q;
                    }
                }
                long va = n * aa - sa * sa, vb = n * bb - sb * sb;
                long minVariance = 18L * 18 * n * n;
                if (va < minVariance || vb < minVariance) continue;
                double score = (n * ab - sa * sb) / Math.sqrt((double) va * vb);
                if (score >= best) {
                    best = score;
                    found = offset;
                }
            }
        }
        return found;
    }
}
