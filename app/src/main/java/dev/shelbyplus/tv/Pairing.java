package dev.shelbyplus.tv;

/** One-use code with a monotonic clock and a global attempt cap. */
final class Pairing {
    private String code="";
    private long until,window;
    private int attempts;
    synchronized String issue(long now){code=Security.code();until=now+300_000;return code;}
    synchronized void revoke(){code="";until=0;}
    synchronized boolean accept(String supplied,long now){
        if(now-window>=60_000){attempts=0;window=now;}
        if(++attempts>5)return false;
        if(code.isEmpty()||now>=until||!Security.same(code,supplied))return false;
        revoke();return true;
    }
}
