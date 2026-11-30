package dev.shelbyplus.tv;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Bounded HTTP/1.1 parser; no chunked bodies, keep-alive, compression or CORS. */
final class Http {
    static final int MAX_BODY=5*1024*1024;
    record Request(String method,String path,Map<String,String> headers,byte[] body) {}
    static Request read(InputStream in) throws IOException {
        ByteArrayOutputStream head=new ByteArrayOutputStream();int b;int found=0;
        while((b=in.read())!=-1){head.write(b);if(head.size()>8192)throw new IOException("Headers too large");byte[] end={13,10,13,10};found=b==end[found]?found+1:b==13?1:0;if(found==4)break;}
        if(found!=4)throw new IOException("Incomplete headers");
        String[] lines=head.toString(StandardCharsets.US_ASCII.name()).split("\r\n");String[] first=lines[0].split(" ");
        if(first.length!=3||!first[2].equals("HTTP/1.1")||!Arrays.asList("GET","POST").contains(first[0])||!first[1].startsWith("/")||first[1].contains(".."))throw new IOException("Invalid request");
        Map<String,String> headers=new HashMap<>();
        for(int n=1;n<lines.length;n++){int colon=lines[n].indexOf(':');if(colon<1)throw new IOException("Invalid header");String key=lines[n].substring(0,colon).toLowerCase(Locale.ROOT);if(headers.put(key,lines[n].substring(colon+1).trim())!=null)throw new IOException("Duplicate header");}
        if(headers.containsKey("transfer-encoding"))throw new IOException("Chunked body unsupported");
        int length=0;try{if(headers.containsKey("content-length"))length=Integer.parseInt(headers.get("content-length"));}catch(NumberFormatException e){throw new IOException("Invalid length");}
        if(length<0||length>MAX_BODY)throw new IOException("Body too large");
        if(first[0].equals("GET")&&length!=0)throw new IOException("Unexpected body");
        byte[] body=new byte[length];int offset=0;while(offset<length){int count=in.read(body,offset,length-offset);if(count<0)throw new IOException("Incomplete body");offset+=count;}
        return new Request(first[0],first[1],headers,body);
    }
    static boolean origin(Request r,String host){return host.equals(r.headers.get("host"))&&(!r.headers.containsKey("origin")||("http://"+host).equals(r.headers.get("origin")));}
    static void write(OutputStream out,int status,String type,byte[] bytes)throws IOException{
        String reason=status==200?"OK":status==401?"Unauthorized":status==403?"Forbidden":status==404?"Not Found":status==429?"Too Many Requests":"Bad Request";
        String head="HTTP/1.1 "+status+" "+reason+"\r\nContent-Type: "+type+"\r\nContent-Length: "+bytes.length+"\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.US_ASCII));out.write(bytes);out.flush();
    }
}
