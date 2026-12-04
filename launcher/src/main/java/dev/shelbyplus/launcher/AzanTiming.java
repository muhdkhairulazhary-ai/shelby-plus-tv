package dev.shelbyplus.launcher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The words of the azan, and when each is being called in a given recording. A muezzin pauses for
 * breath between lines, so the recording's loudness (one value per 100 ms) shows where each line
 * starts; lines are then grouped into the phrases shown on screen. If a recording does not split
 * cleanly (music, echo), phrases follow typical proportions of its length instead.
 */
final class AzanTiming {
    private AzanTiming(){}
    /** {Arabic, transliteration, meaning in Malay}. */
    static final String[][] PHRASES={
        {"اللّٰهُ أَكْبَرُ، اللّٰهُ أَكْبَرُ","Allāhu akbar, Allāhu akbar","Allah Maha Besar, Allah Maha Besar"},
        {"أَشْهَدُ أَنْ لَا إِلٰهَ إِلَّا اللّٰهُ","Asyhadu an lā ilāha illallāh","Aku bersaksi bahawa tiada Tuhan melainkan Allah"},
        {"أَشْهَدُ أَنَّ مُحَمَّدًا رَسُولُ اللّٰهِ","Asyhadu anna Muḥammadar Rasūlullāh","Aku bersaksi bahawa Nabi Muhammad itu pesuruh Allah"},
        {"حَيَّ عَلَى الصَّلَاةِ","Ḥayya ‘alaṣ-ṣalāh","Marilah menunaikan solat"},
        {"حَيَّ عَلَى الْفَلَاحِ","Ḥayya ‘alal-falāḥ","Marilah menuju kejayaan"},
        {"الصَّلَاةُ خَيْرٌ مِنَ النَّوْمِ","Aṣ-ṣalātu khairum minan-naum","Solat itu lebih baik daripada tidur"},
        {"اللّٰهُ أَكْبَرُ، اللّٰهُ أَكْبَرُ","Allāhu akbar, Allāhu akbar","Allah Maha Besar, Allah Maha Besar"},
        {"لَا إِلٰهَ إِلَّا اللّٰهُ","Lā ilāha illallāh","Tiada Tuhan melainkan Allah"}};
    static final String DOA_ARABIC="اللّٰهُمَّ رَبَّ هٰذِهِ الدَّعْوَةِ التَّامَّةِ وَالصَّلَاةِ الْقَائِمَةِ، آتِ مُحَمَّدًا الْوَسِيلَةَ وَالْفَضِيلَةَ، وَابْعَثْهُ مَقَامًا مَحْمُودًا الَّذِي وَعَدْتَهُ";
    static final String DOA_MEANING="Ya Allah, Tuhan bagi seruan yang sempurna ini dan solat yang akan didirikan, kurniakanlah kepada Nabi Muhammad al-wasilah dan kelebihan, dan bangkitkanlah baginda di kedudukan terpuji yang Engkau janjikan.";

    /** Phrases shown, as indices into {@link #PHRASES}: 7 normally, 8 at Subuh. */
    static int[] phrases(boolean fajr){return fajr?new int[]{0,1,2,3,4,5,6,7}:new int[]{0,1,2,3,4,6,7};}
    /** Which shown phrase each sung line belongs to (takbir sung as two lines; each call twice). */
    static int[] lines(boolean fajr){return fajr?new int[]{0,0,1,1,2,2,3,3,4,4,5,5,6,7}:new int[]{0,0,1,1,2,2,3,3,4,4,5,6};}
    /** Typical share of the recording per shown phrase, for recordings that do not split cleanly. */
    private static double[] weights(boolean fajr){return fajr?new double[]{1.6,2,2,2,2,2,1,1}:new double[]{1.6,2,2,2,2,1,1};}

    /**
     * Start/end (ms) of each sung line, or null if the loudness does not split into the expected
     * number of lines. {@code db}: loudness per frame in dB; extra trailing parts (outro) are ignored.
     */
    static long[] segment(float[] db,int frameMs,boolean fajr){
        int expected=lines(fajr).length;if(db==null||db.length<expected*10)return null;
        float[] smooth=new float[db.length];
        for(int i=0;i<db.length;i++){float s=0;int n=0;for(int k=i-1;k<=i+1;k++)if(k>=0&&k<db.length){s+=db[k];n++;}smooth[i]=s/n;}
        float[] sorted=smooth.clone();Arrays.sort(sorted);float median=sorted[sorted.length/2];
        int minSeg=Math.max(1,2500/frameMs),maxJoin=Math.max(1,300/frameMs);
        for(float off:new float[]{5,7,9,4,11,3,13}){
            List<int[]> runs=runs(smooth,median-off,maxJoin,minSeg);
            if(runs.size()>=expected){
                long[] out=new long[expected*2];
                for(int i=0;i<expected;i++){out[i*2]=(long)runs.get(i)[0]*frameMs;out[i*2+1]=(long)runs.get(i)[1]*frameMs;}
                return out;
            }
        }
        return null;
    }
    private static List<int[]> runs(float[] v,float threshold,int maxJoin,int minSeg){
        List<int[]> raw=new ArrayList<>();int start=-1;
        for(int i=0;i<=v.length;i++){boolean on=i<v.length&&v[i]>=threshold;if(on&&start<0)start=i;if(!on&&start>=0){raw.add(new int[]{start,i});start=-1;}}
        List<int[]> joined=new ArrayList<>();
        for(int[] r:raw){if(!joined.isEmpty()&&r[0]-joined.get(joined.size()-1)[1]<maxJoin)joined.get(joined.size()-1)[1]=r[1];else joined.add(r);}
        List<int[]> out=new ArrayList<>();for(int[] r:joined)if(r[1]-r[0]>=minSeg)out.add(r);return out;
    }

    /** The shown phrase (0-based, into {@link #phrases}) at {@code positionMs}. */
    static int phraseAt(long[] segments,boolean fajr,long positionMs,long durationMs){
        int[] map=lines(fajr);
        if(segments!=null&&segments.length==map.length*2){
            int line=0;for(int i=0;i<map.length;i++)if(positionMs>=segments[i*2]-400)line=i;
            return map[line];
        }
        double[] w=weights(fajr);double total=0;for(double x:w)total+=x;
        if(durationMs<=0)return 0;double at=Math.max(0,Math.min(1,positionMs/(double)durationMs))*total,acc=0;
        for(int i=0;i<w.length;i++){acc+=w[i];if(at<acc)return i;}
        return w.length-1;
    }
    static String encode(long[] segments){if(segments==null)return "";StringBuilder b=new StringBuilder();for(long v:segments){if(b.length()>0)b.append(',');b.append(v);}return b.toString();}
    static long[] decode(String s){
        if(s==null||s.isEmpty())return null;String[] p=s.split(",");long[] out=new long[p.length];
        try{for(int i=0;i<p.length;i++)out[i]=Long.parseLong(p[i].trim());}catch(NumberFormatException e){return null;}
        return out;
    }
}
