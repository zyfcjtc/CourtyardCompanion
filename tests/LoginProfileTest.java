package dev.y700.duallab;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.Arrays;
import javax.imageio.ImageIO;

/** No screenshots are included. An optional directory argument enables local replay. */
public final class LoginProfileTest {
    private static int checks;
    private static void check(boolean ok, String label) {
        checks++;
        if (!ok) throw new AssertionError(label);
    }
    private static ByteBuffer empty() { return ByteBuffer.allocate(1280 * 720 * 4); }
    private static int pos(int x, int y) { return ((719 - y) * 1280 + x) * 4; }
    private static void box(ByteBuffer b, int x, int y, int w, int h, int rgb) {
        for (int i = 0; i < w; i++)
            for (int j = 0; j < h; j++)
                b.putInt(pos(x + i, y + j), rgb << 8 | 255);
    }
    private static void server(ByteBuffer b, int i) {
        int left = 456 + i * 334;
        box(b, left, 144, 254, 30, 0xb5b5b5);
        box(b, left, 221, 254, 22, 0x727272);
        box(b, left + 50, 225, 16, 15, 0x191919);
        for (int k = 0; k < 13; k++) {
            box(b, left + 70 + 8*k, 149, 3, 17, 0x373737);
            box(b, left + 78 + 8*k, 224, 3, 13, 0xe5e5e5);
        }
    }
    private static void role(ByteBuffer b, int i) {
        int y = 127 + 123 * i;
        box(b, 115, y, 208, 36, 0x908173);
        for (int k = 0; k < 12; k++) {
            box(b, 121 + 11*k, y + 5, 9, 23, 0x30354a);
            box(b, 124 + 11*k, y + 7, 3, 19, 0xefefef);
        }
    }
    private static ByteBuffer frame(File folder, String stem) throws Exception {
        BufferedImage image = ImageIO.read(new File(folder, stem + ".png"));
        if (image.getWidth()!=1280 || image.getHeight()!=720) throw new IllegalArgumentException("size");
        ByteBuffer b = empty();
        for (int y = 0; y < 720; y++)
            for (int x = 0; x < 1280; x++)
                b.putInt(pos(x,y), image.getRGB(x,y) << 8 | 255);
        return b.asReadOnlyBuffer();
    }
    private static void replay(File folder) throws Exception {
        ByteBuffer first = frame(folder, "region"), two = frame(folder, "region2");
        EntryPatch ref = LoginProfile.read(first, false, 0);
        check(ref != null && LoginProfile.read(first, false, 1) == null, "single visible card");
        check(LoginProfile.find(two, false, ref) == 1, "same server, moved right");
        check(LoginProfile.find(first, false, LoginProfile.read(two, false, 1)) == 0, "moved left");
        EntryPatch other = LoginProfile.read(two, false, 0);
        check(other != null && LoginProfile.find(two, false, other) == 0, "first of two");
        check(LoginProfile.find(first, false, other) == -1, "same server, wrong nickname");
        ByteBuffer source = frame(folder, "role"), target = frame(folder, "role3");
        for (int i = 0; i < 4; i++) {
            EntryPatch row = LoginProfile.read(source, true, i);
            if (i < 2) check(row != null && LoginProfile.find(target, true, row) == i, "role " + i);
            else check(row == null && LoginProfile.read(target, true, i) == null, "empty role " + i);
        }
        for (String s : new String[]{"title", "title2", "role2"}) {
            ByteBuffer b = frame(folder, s);
            for (int i = 0; i < 4; i++) check(LoginProfile.read(b,true,i)==null, "not a stable role list");
            for (int i = 0; i < 2; i++) check(LoginProfile.read(b,false,i)==null, "not a region list");
        }
    }
    public static void main(String[] args) throws Exception {
        ByteBuffer b = empty();
        check(LoginProfile.read(null,false,0)==null, "null");
        check(LoginProfile.read(ByteBuffer.allocate(3),true,0)==null, "short");
        check(LoginProfile.read(b,false,-1)==null && LoginProfile.read(b,false,2)==null, "region bounds");
        check(LoginProfile.read(b,true,-1)==null && LoginProfile.read(b,true,4)==null, "role bounds");
        check(LoginProfile.read(b,false,0)==null && LoginProfile.read(b,true,0)==null, "blank");
        server(b,0);
        b.position(25);
        EntryPatch card = LoginProfile.read(b.asReadOnlyBuffer(),false,0);
        check(card!=null && LoginProfile.find(b,false,card)==0 && b.position()==25, "single");
        box(b,520,181,112,24,0xffffff);
        box(b,508,229,6,5,0xd0d0d0);
        check(Arrays.equals(card.gray,LoginProfile.read(b,false,0).gray), "ignore elapsed time and level");
        Arrays.fill(card.gray, (byte)0);
        check(LoginProfile.find(b,false,card)==0, "preview edits cannot change the saved identity");
        server(b,1);
        check(LoginProfile.find(b,false,card)==-1, "duplicate");
        byte[] scratch=EntryPatch.scratch(1);
        check(Arrays.equals(scratch,new byte[scratch.length]),"duplicate rejection clears the label buffer");
        box(b,524,146,32,23,0xaaaaaa);
        check(LoginProfile.find(b,false,card)==1, "different server");
        box(b,964,227,6,10,0x797979);
        check(LoginProfile.find(b,false,card)==-1, "changed suffix");
        b=empty();role(b,3);
        EntryPatch row=LoginProfile.read(b,true,3);
        check(row!=null && LoginProfile.find(b,true,row)==3, "fourth row");
        check(row.gray.length==208*36 && row.encode().length==208*36+16, "exclude larger card buffer tail");
        Arrays.fill(row.gray, (byte)0);
        check(LoginProfile.find(b,true,row)==3, "role matching uses the immutable sample");
        check(LoginProfile.find(b,true,card)==-1 && LoginProfile.find(b,false,row)==-1, "wrong type");
        role(b,0);
        check(LoginProfile.find(b,true,row)==-1, "duplicate row");
        box(b,115,127+123*3,208,36,0x808080);
        check(LoginProfile.find(b,true,row)==0, "row moved");
        if(args.length>0)replay(new File(args[0]));
        System.out.println("LoginProfile "+checks+" checks passed");
    }
}
