package com.thorgarage.launcher;
import org.json.*; import java.io.*; import java.nio.file.*;
/** Update rules, then with "live" the real GitHub page and a full download. */
public class UpdateTest {
  static int n; static void ok(boolean b,String m){ if(!b) throw new AssertionError(m); n++; System.out.println("ok  "+m);}
  static final String D="sha256:"+"a".repeat(64), U="https://github.com/benm0ra/Runners-Dual-Screen/releases/download/";
  static String rel(String tag,String name,String url,String digest,boolean draft){ return "{\"tag_name\":\""+tag+"\",\"draft\":"+draft+",\"prerelease\":true,\"body\":\"Intro\\r\\n### New in "+tag+"\\r\\n- **Auto Tune** finds it\\r\\n- See [here](https://x)\\r\\n\\r\\n### Older\\r\\n- no\",\"assets\":[{\"name\":\""+name+"\",\"state\":\"uploaded\",\"size\":10,\"digest\":\""+digest+"\",\"browser_download_url\":\""+url+"\"}]}"; }
  static String good(String tag){ return rel(tag,"Runners-Dual-Screen.apk",U+tag+"/Runners-Dual-Screen.apk",D,false); }
  public static void main(String[] a) throws Exception {
    String[] order={"1.2-alpha","1.6-alpha","1.6-alpha.2","1.6-beta","1.6-rc1","1.6","1.6.1","1.10-alpha","2.0"};
    for(int i=1;i<order.length;i++) ok(Updates.compare(order[i-1],order[i])<0&&Updates.compare(order[i],order[i-1])>0,order[i-1]+" is older than "+order[i]);
    JSONObject u=Updates.newest("["+good("v1.2-alpha")+","+good("v1.10-alpha")+","+good("v1.7-alpha")+"]","1.6-alpha");
    ok(u.getString("version").equals("1.10-alpha"),"picks the newest, not the first"); ok(u.getString("notes").equals("Auto Tune finds it\nSee here"),"reads what's new "+u.getString("notes"));
    ok(Updates.newest("["+good("v1.7-alpha")+"]","1.7-alpha")==null&&Updates.newest("["+good("v1.2-alpha")+"]","1.7-alpha")==null&&Updates.newest("[]","1.7-alpha")==null,"never offers the same or an older version");
    ok(Updates.newest("["+rel("v9.0","Runners-Dual-Screen.apk",U+"x",D,true)+","+rel("v9.0","other.apk",U+"x",D,false)+","+rel("v9.0","Runners-Dual-Screen.apk","https://github.com/someone/else/releases/download/a.apk",D,false)+","+rel("v9.0","Runners-Dual-Screen.apk",U+"x","",false)+","+good("nightly")+"]","1.7-alpha")==null,"ignores drafts, other files, other projects, missing fingerprints and odd names");
    File f=File.createTempFile("upd",""); Files.write(f.toPath(),"abc".getBytes()); ok(Updates.sha256(f,(x,y)->true).equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"),"fingerprint");
    if(a.length>0){
      JSONObject l=Updates.newest(Itch.publicPage(Updates.API),"1.0"); ok(l!=null,"live: found "+l.getString("version")+", "+l.getLong("size")/1000000+" MB");
      File d=new File(Files.createTempDirectory("live").toFile(),"a.apk");
      try{ Updates.download(l,d,(x,y)->x<50_000_000,(x,y)->true); ok(false,""); }catch(Core.Cancelled e){ ok(!d.exists(),"live: stopped partway"); }
      long[] first={-1}; Updates.download(l,d,(x,y)->{ if(first[0]<0) first[0]=x; return true; },(x,y)->true);
      ok(first[0]>=50_000_000&&d.length()==l.getLong("size"),"live: carried on, finished and matches GitHub's fingerprint");
      l.put("sha256","b".repeat(64)); try{ Updates.download(l,d,(x,y)->true,(x,y)->true); ok(false,""); }catch(IOException e){ ok(!d.exists()&&e.getMessage().contains("doesn't match"),"live: a wrong file is deleted"); }
    }
    System.out.println(n+" update checks passed");
  }
}
