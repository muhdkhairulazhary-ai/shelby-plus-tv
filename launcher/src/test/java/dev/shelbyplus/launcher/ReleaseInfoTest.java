package dev.shelbyplus.launcher;
import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
public class ReleaseInfoTest {
 private static final String SHA="ab".repeat(32);
 private JSONObject release(String body,String name,String url)throws Exception{
  return new JSONObject().put("tag_name","launcher-v0.5.1").put("body",body).put("assets",new JSONArray().put(new JSONObject().put("name",name).put("browser_download_url",url).put("size",123)));
 }
 private static final String URL="https://github.com/muhdkhairulazhary-ai/shelby-plus-tv/releases/download/launcher-v0.5.1/shelby-plus-launcher-0.5.1.apk";
 @Test public void parsesPublishedRelease()throws Exception{
  ReleaseInfo.Release r=ReleaseInfo.parse(release("Shelby+ 0.5.1\nversionCode: 9\nsha256: "+SHA.toUpperCase()+"\n","shelby-plus-launcher-0.5.1.apk",URL));
  assertEquals("0.5.1",r.version());assertEquals(9,r.code());assertEquals(SHA,r.sha256());assertEquals(URL,r.url());
 }
 @Test public void rejectsIncompleteOrForeign()throws Exception{
  assertNull(ReleaseInfo.parse(release("versionCode: 9","shelby-plus-launcher-0.5.1.apk",URL)));
  assertNull(ReleaseInfo.parse(release("versionCode: x\nsha256: "+SHA,"shelby-plus-launcher-0.5.1.apk",URL)));
  assertNull(ReleaseInfo.parse(release("versionCode: 9\nsha256: "+SHA,"other.apk",URL)));
  assertNull(ReleaseInfo.parse(release("versionCode: 9\nsha256: "+SHA,"shelby-plus-launcher-0.5.1.apk","https://evil.example/x.apk")));
  assertNull(ReleaseInfo.parse(release("versionCode: 9\nsha256: "+SHA,"shelby-plus-launcher-0.5.1.apk",URL).put("prerelease",true)));
 }
}
