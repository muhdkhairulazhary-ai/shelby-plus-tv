package dev.shelbyplus.launcher;
import org.junit.Test;
import java.io.*;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import static org.junit.Assert.*;
public class RemoteHttpTest {
 private RemoteHttp.Request req(String raw)throws IOException{return RemoteHttp.read(new ByteArrayInputStream(raw.getBytes(StandardCharsets.ISO_8859_1)));}
 @Test public void parsesRequestQueryCookieAndBody()throws Exception{
  RemoteHttp.Request r=req("POST /api/azan/upload?kind=fajr&name=Azan%20Subuh HTTP/1.1\r\nHost: x\r\nCookie: a=1; shelby=abc\r\nContent-Length: 5\r\n\r\nhelloEXTRA");
  assertEquals("POST",r.method());assertEquals("/api/azan/upload",r.path());assertEquals("fajr",r.param("kind"));assertEquals("Azan Subuh",r.param("name"));
  assertEquals("abc",r.cookie("shelby"));assertEquals("",r.cookie("none"));assertEquals("hello",new String(r.bodyBytes(100),StandardCharsets.UTF_8));
 }
 @Test(expected=IOException.class) public void rejectsChunked()throws Exception{req("POST / HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n");}
 @Test(expected=IOException.class) public void rejectsGarbage()throws Exception{req("HELLO\r\n\r\n");}
 @Test(expected=IOException.class) public void rejectsOversizeBody()throws Exception{req("POST / HTTP/1.1\r\nContent-Length: 50\r\n\r\n"+"x".repeat(50)).bodyBytes(10);}
 @Test(expected=IOException.class) public void rejectsHugeHeaders()throws Exception{req("GET / HTTP/1.1\r\nX: "+"a".repeat(RemoteHttp.MAX_HEADER)+"\r\n\r\n");}
 @Test public void onlyHomeNetworks()throws Exception{
  for(String ok:new String[]{"192.168.1.5","10.0.0.2","172.16.4.1","127.0.0.1","169.254.1.1","fd12::1","fe80::1"})assertTrue(ok,RemoteHttp.lan(InetAddress.getByName(ok)));
  for(String bad:new String[]{"8.8.8.8","100.64.0.1","172.32.0.1","2001:4860::1"})assertFalse(bad,RemoteHttp.lan(InetAddress.getByName(bad)));
 }
 @Test public void pairingIssuesTokenOnceAndLocksAfterFailures(){
  RemoteHttp.Pairing p=new RemoteHttp.Pairing(new SecureRandom(),List.of());long now=1_000_000;
  String code=p.newCode(now);assertEquals(6,code.length());
  assertNull(p.pair("000000".equals(code)?"111111":"000000",now));
  String token=p.pair(code,now);assertNotNull(token);assertTrue(p.valid(token));assertFalse(p.valid("x".repeat(64)));
  assertNull("code is single-use",p.pair(code,now));
  code=p.newCode(now);for(int i=0;i<RemoteHttp.Pairing.MAX_FAILS;i++)p.pair("abc",now);
  assertTrue(p.locked(now));assertNull(p.pair(code,now));
  code=p.newCode(now+RemoteHttp.Pairing.LOCK_MS);assertNull("expired",p.pair(code,now+RemoteHttp.Pairing.LOCK_MS+RemoteHttp.Pairing.CODE_TTL_MS));
  p.forgetAll();assertFalse(p.valid(token));
 }
 @Test public void savedTokensSurviveRestartAsHashesOnly(){
  RemoteHttp.Pairing p=new RemoteHttp.Pairing(new SecureRandom(),List.of());String token=p.pair(p.newCode(0),0);
  List<String> saved=p.hashes();assertFalse(saved.contains(token));assertTrue(new RemoteHttp.Pairing(new SecureRandom(),saved).valid(token));
 }
}
