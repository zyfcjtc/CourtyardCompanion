package dev.y700.duallab;

import dev.y700.duallab.EntryAnchors.Control;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import javax.imageio.ImageIO;

/** Synthetic controls plus optional local title-page regression frames. */
public final class EntryAnchorsTest {
    private static final ByteBuffer frame = ByteBuffer.allocateDirect(1280 * 720 * 4);
    private static int checks;

    private static void check(boolean ok, String why) {
        checks++;
        if (!ok) throw new AssertionError(why);
    }

    private static void pixel(int x, int y, int rgba) {
        frame.putInt(((719 - y) * 1280 + x) * 4, rgba);
    }

    private static void paint(Control c, int dx, int dy, boolean erase) {
        for (int y = 0; y < c.h; y++) {
            for (int x = 0; x < c.w; x++) {
                int shade = (57 * x + 43 * y + 29 * c.ordinal() + x * y) & 255;
                int color = shade * 0x01010100 | 255;
                if (c == Control.CHECK) {
                    boolean tick = Math.abs(y - (29 - Math.abs(x - 18) * .75)) < 4;
                    color = tick ? 0xffe8c5ff : 0x282828ff;
                }
                pixel(x + c.x + dx, y + c.y + dy, erase ? 0 : color);
            }
        }
    }

    private static void rim(int row, boolean enabled) {
        for (int y = 137 + row * 123; y <= 193 + row * 123; y++) {
            pixel(9, y, enabled ? 0xffe8c5ff : 0);
        }
    }

    private static void strip(int rgba) {
        // Include the three neighbors on each side sampled by the edge detector.
        for (int y = 512; y < 539; y++) {
            for (int x = 523; x < 666; x++) pixel(x, y, rgba);
        }
    }

    private static void lettering(int lights, int edges, int green, int blue, int dark) {
        strip(0x646464ff);
        // Seven pixels apart keeps the two edge samples of adjacent dots independent.
        for (int i = 0; i < lights; i++) {
            int x = 551 + 7 * (i % 10), y = 518 + i / 10;
            pixel(x, y, 0x960000ff | (green << 16) | (blue << 8));
            if (i < edges) pixel(x + (i % 2 == 0 ? -3 : 3), y, 0x640064ff | (dark << 16));
        }
    }

    private static void marker(boolean visible) {
        for (int y = 515; y <= 533; y++) {
            for (int x = 684; x < 695; x++) pixel(x, y, visible ? 0x947454ff : 0);
            for (int x = 734; x < 752; x++) pixel(x, y, visible ? 0x947454ff : 0);
        }
    }

    private static void serverChecks(EntryAnchors anchors, ByteBuffer input) {
        check(!anchors.serverReady(null), "missing server frame");
        for (Control c : Control.values()) if (c.source.equals("title")) paint(c, 0, 0, false);
        marker(true);
        check(anchors.title(input) && !anchors.serverReady(input), "title before server name loads");
        strip(0xffffffff);
        check(!anchors.serverReady(input), "solid white strip has no lettering edges");

        lettering(139, 64, 148, 128, 92);
        check(!anchors.serverReady(input), "139 bright pixels");
        pixel(525, 525, 0xffffffff);
        pixel(663, 525, 0xffffffff);
        pixel(531, 511, 0xffffffff);
        pixel(531, 539, 0xffffffff);
        check(!anchors.serverReady(input), "pixels outside the server strip do not count");
        pixel(525, 525, 0);
        pixel(663, 525, 0);
        pixel(531, 511, 0);
        pixel(531, 539, 0);
        lettering(140, 63, 148, 128, 92);
        check(!anchors.serverReady(input), "63 lettering edges");
        lettering(140, 64, 147, 128, 92);
        check(!anchors.serverReady(input), "green must reach 148");
        lettering(140, 64, 148, 127, 92);
        check(!anchors.serverReady(input), "blue must reach 128");
        lettering(140, 64, 148, 128, 93);
        check(!anchors.serverReady(input), "edge neighbor must be below 93");
        lettering(140, 64, 148, 128, 92);
        check(anchors.title(input) && anchors.serverReady(input), "140 bright pixels and 64 edges");
        marker(false);
        check(!anchors.serverReady(input), "lettering alone without the server strip");
        marker(true);
        ByteBuffer shortFrame = input.duplicate();
        shortFrame.limit(shortFrame.limit() - 1);
        check(!anchors.serverReady(shortFrame), "truncated frame despite visible lettering");

        for (Control c : Control.values()) {
            if (c.source.equals("title")) paint(c, 0, 0, true);
            if (c.source.equals("region")) paint(c, 0, 0, false);
        }
        check(anchors.region(input) && anchors.serverReady(input) && !anchors.title(input),
                "lettering on a region list cannot establish the title page");
        for (Control c : Control.values()) if (c.source.equals("region")) paint(c, 0, 0, true);
        strip(0);
    }

    private static void stableServerChecks(ByteBuffer input) {
        EntryAnchors.ServerLabel left = new EntryAnchors.ServerLabel(), right = new EntryAnchors.ServerLabel();
        int[] hit = {640,596};
        check(!left.observe(input, 0) && !right.learned(input, hit, 0), "first sample cannot enter");
        check(!left.observe(input, 679) && left.observe(input, 680), "label must settle for 680 ms");
        check(!right.learned(input, null, 670) && !right.learned(input, hit, 700), "lost the learned button");
        check(!right.learned(input, new int[]{745,525}, 1400), "never tap switch even if learned");
        check(!right.learned(input, hit, 1500) && right.learned(input, hit, 2200), "learned button and label");
        check(!left.observe(input, 2201), "long sample gap resets the wait");
        strip(0);
        check(!right.learned(input, hit, 2900), "available button but lost default server");
        lettering(140, 64, 148, 128, 92);
        check(!left.observe(input, 2900) && !right.learned(input, hit, 3600), "changed label starts over");
        check(left.observe(input, 3580) && right.learned(input, hit, 4280), "two independent stable labels");
        strip(0);
        for (int y = 512; y < 520; y++) for (int x = 526; x < 663; x += 6) pixel(x,y,0xffffffff);
        check(!left.observe(input, 4300), "short band of bright loading artifacts");
        marker(false);
        strip(0);
    }

    private static ByteBuffer png(String stem) throws IOException {
        java.awt.image.BufferedImage image = ImageIO.read(Paths.get("out", stem + ".png").toFile());
        check(image.getWidth()==1280 && image.getHeight()==720, "native entry frame " + stem);
        ByteBuffer data=ByteBuffer.allocate(1280*720*4);
        for(int y=719;y>=0;y--) for(int x=0;x<1280;x++) data.putInt((image.getRGB(x,y)<<8)|255);
        data.flip();
        return data;
    }

    private static void localServerChecks() throws IOException {
        Path pack=Paths.get("assets/entry.dat");
        if(!Files.isRegularFile(pack))return;
        for(String name:new String[]{"title","title2","titlelive"})
            if(!Files.isRegularFile(Paths.get("out/v08/"+name+".png")))return;
        EntryAnchors anchors=new EntryAnchors(new ByteArrayInputStream(Files.readAllBytes(pack)));
        ByteBuffer blank=png("v08/title"), loaded=png("v08/title2"), later=png("v08/titlelive");
        LearnedButton button=LearnedButton.teach(blank,640,596);
        EntryAnchors.ServerLabel gate=new EntryAnchors.ServerLabel();
        check(anchors.title(blank)&&button.find(blank)!=null&&!anchors.serverReady(blank),
              "both entry routes see a button before the server loads");
        check(!gate.learned(blank,button.find(blank),0)&&!gate.learned(blank,button.find(blank),2000),
              "elapsed time alone cannot authorize a learned tap");
        check(anchors.title(loaded)&&anchors.title(later)&&anchors.serverReady(loaded)&&anchors.serverReady(later),
              "two populated title frames");
        check(!gate.learned(loaded,button.find(loaded),2400)&&gate.learned(later,button.find(later),3200),
              "ignore ambient animation while label stays stable");
        for(String name:new String[]{"v08/server","v08/region","v08/role","v08/movie","v013/own34login",
                                      "v013/login0","v013/login1","v013/loginA"}){
            if(!Files.isRegularFile(Paths.get("out",name+".png")))continue;
            ByteBuffer negative=png(name);
            check(!anchors.serverReady(negative), "no populated server label in "+name);
            if(name.equals("v013/own34login"))check(anchors.title(negative)&&button.find(negative)!=null,
                "real delayed title with working button");
        }
    }

    private static byte[] synthetic() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(EntryAnchors.MAGIC);
        for (Control c : Control.values()) {
            paint(c, 0, 0, false);
            out.write(c.capture(frame).encode());
            paint(c, 0, 0, true);
        }
        return bytes.toByteArray();
    }

    private static void rejects(byte[] bytes, String why) {
        try {
            new EntryAnchors(bytes == null ? null : new ByteArrayInputStream(bytes));
            throw new AssertionError("accepted " + why);
        } catch (IOException expected) {
            checks++;
        }
    }

    private static String page(EntryAnchors anchors, ByteBuffer input) {
        String result = "";
        if (anchors.picker(input)) result += "picker";
        if (anchors.title(input)) result += "title";
        if (anchors.region(input)) result += "region";
        if (anchors.role(input)) result += "role";
        if (anchors.movie(input)) result += "movie";
        return result;
    }

    public static void main(String[] args) throws Exception {
        byte[] data = synthetic();
        EntryAnchors anchors = new EntryAnchors(new ByteArrayInputStream(data));
        rejects(null, "missing");
        rejects(Arrays.copyOf(data, 3), "truncated header");
        rejects(Arrays.copyOf(data, data.length - 1), "truncated payload");
        rejects(Arrays.copyOf(data, data.length + 1), "trailing bytes");
        byte[] corrupt = data.clone();
        corrupt[3]++;
        rejects(corrupt, "wrong version");
        corrupt = data.clone();
        corrupt[20]++;
        rejects(corrupt, "CRC mismatch");
        corrupt = data.clone();
        paint(Control.CHOOSE, 1, 0, false);
        Control c = Control.CHOOSE;
        byte[] moved = EntryPatch.from(frame, c.x + 1, c.y, c.w, c.h).encode();
        System.arraycopy(moved, 0, corrupt, 4, moved.length);
        rejects(corrupt, "valid CRC but unexpected location");
        paint(Control.CHOOSE, 1, 0, true);

        ByteBuffer input = frame.asReadOnlyBuffer();
        input.position(345);
        for (ByteBuffer bad : new ByteBuffer[]{null, ByteBuffer.allocate(3), input}) {
            check(page(anchors, bad).isEmpty() && !anchors.selected(bad, 1), "invalid or blank frame");
        }
        for (String name : new String[]{"picker", "title", "region", "role", "movie"}) {
            for (Control part : Control.values()) {
                if (part.source.equals(name)) paint(part, 0, 0, false);
            }
            check(page(anchors, input).equals(name), name);
            for (Control part : Control.values()) {
                if (!part.source.equals(name) || part == Control.CHECK) continue;
                paint(part, 0, 0, true);
                check(page(anchors, input).isEmpty(), "missing " + part);
                paint(part, 0, 0, false);
            }
            for (Control part : Control.values()) {
                if (part.source.equals(name)) paint(part, 0, 0, true);
            }
        }

        serverChecks(anchors, input);
        check(!anchors.serverReady(input), "server name missing");
        for (int y=515; y<=533; y++) for(int x=531;x<=650;x+=7) pixel(x,y,0xddddddff);
        check(anchors.serverReady(input), "server name visible");
        stableServerChecks(input);
        localServerChecks();
        paint(Control.BACK, 0, 0, false);
        paint(Control.FOOT, 0, 0, false);
        for (int row = 0; row < 4; row++) {
            int shift = 123 * (row - 1);
            paint(Control.CHECK, 1, shift - 2, false);
            check(!anchors.selected(input, row), "tick without rim");
            rim(row, true);
            check(anchors.defaultRole(input) == row, "preserve selected role " + row);
            paint(Control.FOOT, 0, 0, true);
            check(anchors.roleBack(input) && !anchors.role(input) && anchors.defaultRole(input) == -1,
                    "back alone cannot authorize a themed role page");
            check(anchors.uniqueCheckedRow(input) == row, "same tick evidence with a changed footer " + row);
            paint(Control.FOOT, 0, 0, false);
            for (int candidate = 0; candidate < 4; candidate++) {
                check(anchors.selected(input, candidate) == (row == candidate), "selection " + row);
            }
            paint(Control.CHECK, 1, shift - 2, true);
            check(!anchors.selected(input, row), "rim without tick");
            rim(row, false);
        }
        check(anchors.defaultRole(input) == -1, "no selected role");
        for (int row : new int[]{0, 1}) {
            paint(Control.CHECK, 1, 123 * (row - 1) - 2, false);
            rim(row, true);
        }
        check(anchors.defaultRole(input) == -1, "ambiguous role selection");
        paint(Control.FOOT, 0, 0, true);
        check(anchors.uniqueCheckedRow(input) == -1, "themed role page with two marks");
        paint(Control.FOOT, 0, 0, false);
        for (int row : new int[]{0, 1}) {
            paint(Control.CHECK, 1, 123 * (row - 1) - 2, true);
            rim(row, false);
        }
        rim(1, true);
        for (int x = 330; x < 384; x++) {
            for (int y = 272; y < 313; y++) pixel(x, y, 0xffe8c5ff);
        }
        check(!anchors.selected(input, 1), "solid yellow is not a checkmark");
        paint(Control.CHECK, 0, 0, false);
        paint(Control.FOOT, 0, 0, true);
        check(!anchors.selected(input, 1), "tick and rim on wrong page");
        for (int row : new int[]{-1, 4, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            check(!anchors.selected(input, row), "invalid row " + row);
        }
        check(input.position() == 345, "preserve caller position");
        System.out.println(checks + " entry-anchor checks passed");
    }
}
