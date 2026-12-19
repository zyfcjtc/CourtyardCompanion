package dev.y700.duallab;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.imageio.ImageIO;

/**
 * Local-only desktop tool. From the project root, compile with EntryPatch and
 * EntryAnchors and run dev.y700.duallab.EntryCalibrate out/v08 assets/entry.dat.
 * Inspect all control boxes before running against a new layout. Keep the PNGs
 * and the generated control data private. No screenshot is written by this tool.
 */
public final class EntryCalibrate {
    private static ByteBuffer frame(Path directory, String stem) throws IOException {
        BufferedImage image = ImageIO.read(directory.resolve(stem + ".png").toFile());
        if (image == null || image.getWidth() != 1280 || image.getHeight() != 720) {
            throw new IOException("Expected a 1280x720 frame for " + stem);
        }
        ByteBuffer rgba = ByteBuffer.allocateDirect(1280 * 720 * 4);
        for (int y = 719; y >= 0; y--) {
            for (int x = 0; x < 1280; x++) {
                int p = image.getRGB(x, y);
                rgba.put((byte)(p >>> 16)).put((byte)(p >>> 8)).put((byte)p).put((byte)255);
            }
        }
        rgba.flip();
        return rgba;
    }

    private static byte[] pack(Path dir) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(EntryAnchors.MAGIC);
        String previous = "";
        ByteBuffer input = null;
        for (EntryAnchors.Control c : EntryAnchors.Control.values()) {
            if (!c.source.equals(previous)) {
                input = frame(dir, c.source);
                previous = c.source;
            }
            try {
                out.write(c.capture(input).encode());
            } catch (IllegalArgumentException ex) {
                throw new IOException("Invalid control " + c, ex);
            }
        }
        return bytes.toByteArray();
    }

    private static void verify(Path directory, EntryAnchors anchors, String stem,
                               String expected, int selected) throws IOException {
        ByteBuffer sample = frame(directory, stem);
        String found = "";
        if (anchors.picker(sample)) found += "picker";
        if (anchors.title(sample)) found += "title";
        if (anchors.region(sample)) found += "region";
        if (anchors.role(sample)) found += "role";
        if (anchors.movie(sample)) found += "movie";
        if (!expected.equals(found)) throw new IOException(stem + " expected " + expected + ", got " + found);
        for (int row = 0; row < 4; row++) {
            if (anchors.selected(sample, row) != (row == selected)) {
                throw new IOException("Unexpected selection in " + stem + " row " + row);
            }
        }
        System.out.println(stem + " -> " + (expected.isEmpty() ? "no match" : expected)
                + (selected < 0 ? "" : " row " + selected));
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("EntryCalibrate FRAME_DIR OUTPUT_FILE");
        Path directory = Paths.get(args[0]), target = Paths.get(args[1]);
        byte[] data = pack(directory);
        EntryAnchors anchors = new EntryAnchors(new ByteArrayInputStream(data));
        verify(directory, anchors, "picker", "picker", -1);
        verify(directory, anchors, "title", "title", -1);
        verify(directory, anchors, "title2", "title", -1);
        if (anchors.serverReady(frame(directory, "title")) || !anchors.serverReady(frame(directory, "title2"))) {
            throw new IOException("Expected server name absent in title.png and visible in title2.png");
        }
        verify(directory, anchors, "server", "", -1);  // modal loading spinner
        verify(directory, anchors, "region", "region", -1);
        verify(directory, anchors, "region2", "region", -1);
        verify(directory, anchors, "role", "role", 1);
        verify(directory, anchors, "role2", "", -1);   // mid-transition fade
        verify(directory, anchors, "role3", "role", 1);
        verify(directory, anchors, "movie", "movie", -1);
        Files.createDirectories(target.toAbsolutePath().getParent());
        Files.write(target, data);
        System.out.println("Verified " + data.length + " control bytes -> " + target);
    }
}
