package dev.shelbyplus.launcher;

import java.util.ArrayList;
import java.util.List;

/**
 * Which Desktop widgets show and in what order (Mockup Z5-4), stored as one string such as
 * "kalendar,jam,solat,-cuaca,bola,main" (a leading minus hides a widget). Pure, tested.
 */
final class DesktopWidgets {
    static final String[] KEYS={"kalendar","jam","solat","cuaca","bola","main"};
    static final String[] NAMES={"Kalendar","Jam analog","Solat","Cuaca","Bola","Sedang main"};
    /** Mockup Z7: big Solat (with its own small clock), Cuaca + Bola, Sedang main; the full calendar and clock are optional. */
    static final String DEFAULT="solat,cuaca,bola,main,-kalendar,-jam";
    /** The 0.36 default: treated as "never customised", so those users get the Z7 layout too. */
    static final String OLD_DEFAULT="kalendar,jam,solat,cuaca,bola,main";
    record Item(String key,boolean on){}
    private DesktopWidgets(){}

    static String name(String key){for(int i=0;i<KEYS.length;i++)if(KEYS[i].equals(key))return NAMES[i];return key;}
    static boolean known(String key){for(String k:KEYS)if(k.equals(key))return true;return false;}
    /** Half-width widgets pair up side by side; Solat and Sedang main take the whole width. */
    static boolean small(String key){return key.equals("kalendar")||key.equals("jam")||key.equals("cuaca")||key.equals("bola");}

    /** Unknown or repeated names are dropped; widgets missing from the string are added at the end, shown. */
    static List<Item> parse(String s){
        if(s==null||s.isBlank()||s.equals(OLD_DEFAULT))s=DEFAULT;
        List<Item> out=new ArrayList<>();List<String> seen=new ArrayList<>();
        for(String raw:s.split(",")){
            String t=raw.trim();boolean on=!t.startsWith("-");if(!on)t=t.substring(1).trim();
            if(known(t)&&!seen.contains(t)){seen.add(t);out.add(new Item(t,on));}
        }
        for(String k:KEYS)if(!seen.contains(k))out.add(new Item(k,true));
        return out;
    }
    static String format(List<Item> items){
        StringBuilder b=new StringBuilder();
        for(Item i:items){if(b.length()>0)b.append(',');if(!i.on())b.append('-');b.append(i.key());}
        return b.toString();
    }
    /** Rows of the column: shown widgets in order, two small ones per row, a wide one on its own row. */
    static List<List<String>> rows(List<Item> items){
        List<List<String>> rows=new ArrayList<>();List<String> pending=null;
        for(Item i:items){
            if(!i.on())continue;
            if(small(i.key())){
                if(pending==null){pending=new ArrayList<>();rows.add(pending);}
                pending.add(i.key());if(pending.size()==2)pending=null;
            }else{pending=null;List<String> r=new ArrayList<>();r.add(i.key());rows.add(r);}
        }
        return rows;
    }
    /** Moves the item at {@code from} one place up (-1) or down (+1); returns the new index. */
    static int move(List<Item> items,int from,int dir){
        int to=from+dir;if(from<0||from>=items.size()||to<0||to>=items.size())return from;
        Item it=items.remove(from);items.add(to,it);return to;
    }
}
