package dev.shelbyplus.tv;
import org.junit.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;
public class HttpTest {
 private Http.Request parse(String raw)throws IOException{return Http.read(new ByteArrayInputStream(raw.getBytes(StandardCharsets.US_ASCII)));}
 @Test public void getParsed()throws Exception{Http.Request r=parse("GET /api/state HTTP/1.1\r\nHost: 192.168.1.2:8765\r\n\r\n");assertEquals("/api/state",r.path());assertEquals(0,r.body().length);}
 @Test public void postBodyReadExactly()throws Exception{Http.Request r=parse("POST /api/pair HTTP/1.1\r\nContent-Length: 2\r\n\r\n{}ignored");assertArrayEquals("{}".getBytes(StandardCharsets.US_ASCII),r.body());}
 @Test public void duplicatedLengthRejected(){assertThrows(IOException.class,()->parse("POST /api/pair HTTP/1.1\r\nContent-Length: 2\r\nContent-Length: 3\r\n\r\n{}"));}
 @Test public void oversizedBodyRejectedBeforeAllocation(){assertThrows(IOException.class,()->parse("POST /api/audio HTTP/1.1\r\nContent-Length: 999999999\r\n\r\n"));}
 @Test public void chunkedAndTruncatedRejected(){assertThrows(IOException.class,()->parse("POST /api/pair HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n"));assertThrows(IOException.class,()->parse("POST /api/pair HTTP/1.1\r\nContent-Length: 3\r\n\r\n{}"));}
 @Test public void traversalRejected(){assertThrows(IOException.class,()->parse("GET /../family HTTP/1.1\r\n\r\n"));}
 @Test public void dnsRebindingHostRejected()throws Exception{Http.Request r=parse("GET /api/state HTTP/1.1\r\nHost: evil.example:8765\r\n\r\n");assertFalse(Http.origin(r,"192.168.1.2:8765"));}
 @Test public void crossOriginRejected()throws Exception{Http.Request r=parse("POST /api/pair HTTP/1.1\r\nHost: 192.168.1.2:8765\r\nOrigin: https://evil.example\r\n\r\n");assertFalse(Http.origin(r,"192.168.1.2:8765"));}
 @Test public void sameOriginAllowed()throws Exception{Http.Request r=parse("POST /api/pair HTTP/1.1\r\nHost: 192.168.1.2:8765\r\nOrigin: http://192.168.1.2:8765\r\n\r\n");assertTrue(Http.origin(r,"192.168.1.2:8765"));}
 @Test public void responsesCannotBeCachedOrFramed()throws Exception{ByteArrayOutputStream out=new ByteArrayOutputStream();Http.write(out,200,"application/json",new byte[0]);String raw=out.toString("US-ASCII");assertTrue(raw.contains("Cache-Control: no-store"));assertTrue(raw.contains("frame-ancestors 'none'"));assertFalse(raw.contains("Access-Control-Allow-Origin"));}
}
