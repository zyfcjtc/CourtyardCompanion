package dev.y700.duallab;

import java.io.IOException;
import java.io.InputStream;

/** One immutable recognition pack. Callers close each stream after use. */
interface AssetSource {
    // Built-in icons use their own geometry. A downloaded source must supply
    // the trusted APK limits retained during validation, never its own limits.
    default TapArea tapLimit(String key,TapArea builtin){return builtin;}

    /** Inclusive match centers in the 1280 x 720 frame, using Vision's integer rounding. */
    final class TapArea {
        static final int PAD=12, EXTRA=8;
        final int left,top,right,bottom;

        private TapArea(int l,int t,int r,int b){left=l;top=t;right=r;bottom=b;}
        static boolean startsBattle(String key){
            switch(key){
                case "FIRE": case "FIGHT_BTN": case "OROCHI_FIRE": case "SC_FIRE1": case "SC_FIRE2":
                case "READY": case "PREPARE_HIGHLIGHT":return true;
                default:return false;
            }
        }
        static boolean guarded(String key){
            switch(key){
                case "UI_CONFIRM": case "YES_BUTTON": case "CANCEL_BUTTON": case "MAX_CONFIRM":
                case "YARD_COMPLETE_TASKS": case "SIX_RIGHT": case "HANA_CLAIM":
                case "ROOM_CREATE": case "INVITE_ENSURE": case "I_ACCEPT": case "AGAIN":
                case "SC_DEPLOY": case "FORMATION": case "PRESET_ENSURE": case "SOUL_TALISMAN":return true;
                default:return startsBattle(key);
            }
        }
        static TapArea centers(int x,int y,int w,int h,int cols,int rows){
            // Clip the search rectangle before accounting for the actual crop size.
            return new TapArea(Math.max(0,x-PAD)+cols/2,Math.max(0,y-PAD)+rows/2,
                Math.min(1280,x+w+PAD)-cols+cols/2,Math.min(720,y+h+PAD)-rows+rows/2);
        }
        TapArea limit(String key){
            int dy=key.equals("I_ACCEPT")?0:EXTRA;
            return new TapArea(left-EXTRA,top-dy,right+EXTRA,bottom+dy);
        }
        boolean contains(int x,int y){return x>=left&&x<=right&&y>=top&&y<=bottom;}
        boolean contains(TapArea other){
            return contains(other.left,other.top)&&contains(other.right,other.bottom);
        }
    }

    InputStream open(String name) throws IOException;
}
