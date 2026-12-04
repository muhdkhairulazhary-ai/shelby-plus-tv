package dev.shelbyplus.launcher;

/** Hijri dates as JAKIM gives them ("1448-06-24"). Day counts ahead are estimates (moon sighting). */
final class Hijri {
    record Date(int year,int month,int day) {}
    static final double MONTH=29.53;
    private Hijri(){}
    static Date parse(String raw){
        if(raw==null)return null;
        String[] p=raw.trim().split("-");if(p.length!=3)return null;
        try{int y=Integer.parseInt(p[0]),m=Integer.parseInt(p[1]),d=Integer.parseInt(p[2]);return y>0&&m>=1&&m<=12&&d>=1&&d<=30?new Date(y,m,d):null;}
        catch(NumberFormatException e){return null;}
    }
    /** 0 during Ramadan; otherwise estimated days until 1 Ramadan. */
    static int daysUntilRamadan(Date d){
        if(d.month()==9)return 0;
        double left=Math.max(0,MONTH-d.day());
        int months=d.month()<9?8-d.month():(12-d.month())+8;
        return (int)Math.round(left+months*MONTH);
    }
    static int nextRamadanYear(Date d){return d.month()<=9?d.year():d.year()+1;}
    /** Share of the year from the last Ramadan's end to the next one's start, for a progress bar. */
    static float progressToRamadan(Date d){if(d.month()==9)return 1f;float total=(float)(11*MONTH);return Math.max(0f,Math.min(1f,1f-daysUntilRamadan(d)/total));}
}
