package dev.shelbyplus.launcher;

import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Minimal HTTP/1.1 for the home-Wi-Fi phone remote. Pure Java so it is unit-tested on the JVM. */
final class RemoteHttp {
    static final int MAX_HEADER=16*1024;
    private RemoteHttp(){}

    record Request(String method,String path,Map<String,String> query,Map<String,String> headers,InputStream body,long length) {
        String header(String name){String v=headers.get(name.toLowerCase(Locale.ROOT));return v==null?"":v;}
        String cookie(String name){
            for(String part:header("cookie").split(";")){String p=part.trim();int eq=p.indexOf('=');if(eq>0&&p.substring(0,eq).equals(name))return p.substring(eq+1);}
            return "";
        }
        String param(String name){String v=query.get(name);return v==null?"":v;}
        byte[] bodyBytes(int max)throws IOException{
            if(length>max)throw new IOException("Terlalu besar");
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;
            while((n=body.read(buf))!=-1){out.write(buf,0,n);if(out.size()>max)throw new IOException("Terlalu besar");}
            return out.toByteArray();
        }
    }

    static Request read(InputStream in)throws IOException{
        ByteArrayOutputStream head=new ByteArrayOutputStream();int state=0;
        while(state<4){
            int b=in.read();if(b==-1)throw new IOException("Sambungan ditutup");
            head.write(b);if(head.size()>MAX_HEADER)throw new IOException("Header terlalu besar");
            state=(b=='\r'&&(state==0||state==2))?state+1:(b=='\n'&&(state==1||state==3))?state+1:(b=='\r'?1:0);
        }
        String[] lines=head.toString(StandardCharsets.ISO_8859_1.name()).split("\r\n");
        String[] first=lines[0].split(" ");if(first.length!=3||!first[2].startsWith("HTTP/1."))throw new IOException("Permintaan tidak sah");
        Map<String,String> headers=new LinkedHashMap<>();
        for(int i=1;i<lines.length;i++){int c=lines[i].indexOf(':');if(c>0)headers.put(lines[i].substring(0,c).trim().toLowerCase(Locale.ROOT),lines[i].substring(c+1).trim());}
        if(headers.containsKey("transfer-encoding"))throw new IOException("Chunked tidak disokong");
        long length=0;String cl=headers.get("content-length");
        if(cl!=null){try{length=Long.parseLong(cl);}catch(NumberFormatException e){throw new IOException("Content-Length tidak sah");}if(length<0)throw new IOException("Content-Length tidak sah");}
        String target=first[1];int q=target.indexOf('?');String path=q<0?target:target.substring(0,q);
        Map<String,String> query=new LinkedHashMap<>();
        if(q>=0)for(String pair:target.substring(q+1).split("&")){if(pair.isEmpty())continue;int eq=pair.indexOf('=');
            query.put(decode(eq<0?pair:pair.substring(0,eq)),eq<0?"":decode(pair.substring(eq+1)));}
        return new Request(first[0].toUpperCase(Locale.ROOT),path,query,headers,new Limited(in,length),length);
    }
    private static String decode(String s){try{return URLDecoder.decode(s,"UTF-8");}catch(Exception e){return "";}}

    /** Home networks only: loopback, private IPv4, link-local and IPv6 unique-local; never public addresses. */
    static boolean lan(InetAddress address){
        if(address==null)return false;
        if(address.isLoopbackAddress()||address.isSiteLocalAddress()||address.isLinkLocalAddress())return true;
        if(address instanceof Inet6Address){byte first=address.getAddress()[0];return (first&0xfe)==0xfc;}
        return false;
    }

    static void respond(OutputStream out,int status,String type,byte[] body,List<String> extraHeaders)throws IOException{
        StringBuilder head=new StringBuilder("HTTP/1.1 ").append(status).append(' ').append(reason(status)).append("\r\n");
        head.append("Content-Type: ").append(type).append("\r\nContent-Length: ").append(body.length).append("\r\n");
        head.append("Cache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nX-Frame-Options: DENY\r\nConnection: close\r\n");
        if(extraHeaders!=null)for(String h:extraHeaders)head.append(h).append("\r\n");
        head.append("\r\n");out.write(head.toString().getBytes(StandardCharsets.ISO_8859_1));out.write(body);out.flush();
    }
    private static String reason(int s){switch(s){case 200:return "OK";case 204:return "No Content";case 400:return "Bad Request";case 401:return "Unauthorized";case 403:return "Forbidden";case 404:return "Not Found";case 405:return "Method Not Allowed";case 413:return "Payload Too Large";case 429:return "Too Many Requests";default:return "Error";}}

    // ---------- pairing ----------
    /** A short code shown on the TV becomes a long random token kept by the phone browser. */
    static final class Pairing {
        static final long CODE_TTL_MS=10*60_000L,LOCK_MS=5*60_000L;static final int MAX_FAILS=5,MAX_DEVICES=6;
        private final SecureRandom random;private String code="";private long codeUntil,lockedUntil;private int fails;
        private final List<String> tokenHashes=new ArrayList<>();
        Pairing(SecureRandom random,List<String> savedHashes){this.random=random;tokenHashes.addAll(savedHashes);}
        synchronized String newCode(long now){code=String.format(Locale.ROOT,"%06d",random.nextInt(1_000_000));codeUntil=now+CODE_TTL_MS;fails=0;lockedUntil=0;return code;}
        synchronized String code(long now){return now<codeUntil?code:"";}
        /** Returns a new token on success, null on failure (wrong, expired or locked out). */
        synchronized String pair(String attempt,long now){
            if(now<lockedUntil||code.isEmpty()||now>=codeUntil)return null;
            if(!MessageDigest.isEqual(code.getBytes(StandardCharsets.UTF_8),attempt.trim().getBytes(StandardCharsets.UTF_8))){
                if(++fails>=MAX_FAILS){lockedUntil=now+LOCK_MS;code="";codeUntil=0;}
                return null;
            }
            code="";codeUntil=0;fails=0;
            byte[] raw=new byte[32];random.nextBytes(raw);String token=hex(raw);
            tokenHashes.add(hash(token));while(tokenHashes.size()>MAX_DEVICES)tokenHashes.remove(0);
            return token;
        }
        synchronized boolean valid(String token){if(token==null||token.length()!=64)return false;String h=hash(token);for(String t:tokenHashes)if(MessageDigest.isEqual(t.getBytes(StandardCharsets.UTF_8),h.getBytes(StandardCharsets.UTF_8)))return true;return false;}
        synchronized boolean locked(long now){return now<lockedUntil;}
        synchronized List<String> hashes(){return new ArrayList<>(tokenHashes);}
        synchronized void forgetAll(){tokenHashes.clear();code="";codeUntil=0;}
        synchronized int devices(){return tokenHashes.size();}
    }
    static String hash(String token){try{return hex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
    static String hex(byte[] bytes){StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02x",b));return s.toString();}

    /** Never reads past Content-Length, so a client cannot stream forever. */
    private static final class Limited extends FilterInputStream {
        private long left;
        Limited(InputStream in,long length){super(in);left=length;}
        @Override public int read()throws IOException{if(left<=0)return -1;int b=super.read();if(b>=0)left--;return b;}
        @Override public int read(byte[] b,int off,int len)throws IOException{if(left<=0)return -1;int n=super.read(b,off,(int)Math.min(len,left));if(n>0)left-=n;return n;}
        @Override public void close(){}
    }
}
