package dev.shelbyplus.tv;

/** A quiz pass survives leaving the app for 60 seconds; settings changes revoke all passes. */
public final class Passes {
    private String key="";
    private long until;
    public synchronized void grant(String key,long now) { this.key=key; until=now+60_000; }
    public synchronized boolean has(String key,long now) { return this.key.equals(key) && now<until; }
    public synchronized void active(String key,long now) { if(this.key.equals(key)&&now<until) until=now+60_000; }
    public synchronized void clear() { key=""; until=0; }
}
