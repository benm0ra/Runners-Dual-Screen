package com.thorgarage.launcher;
import com.sun.net.httpserver.*; import java.io.*; import java.net.*; import java.nio.file.*; import java.util.*;
/** Runs the itch.io code against a fake server on this computer. */
public class ItchTest {
  static int n; static void ok(boolean b,String m){ if(!b) throw new AssertionError(m); n++; System.out.println("ok  "+m);}
  static void send(HttpExchange x,int c,byte[] b) throws IOException { x.sendResponseHeaders(c,b.length==0?-1:b.length); if(b.length>0) x.getResponseBody().write(b); x.close(); }
  static boolean leaked=false, cut=true; static int ranges=0;
  public static void main(String[] a) { try { run(); } catch(Throwable t) { t.printStackTrace(); System.exit(1); } }
  static void run() throws Exception {
    byte[] file=new byte[900000]; new Random(1).nextBytes(file);
    HttpServer cdn=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0), api=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
    String cu="http://127.0.0.1:"+cdn.getAddress().getPort(), au="http://127.0.0.1:"+api.getAddress().getPort();
    cdn.createContext("/",x->{ if(x.getRequestHeaders().containsKey("Authorization")) leaked=true; String r=x.getRequestHeaders().getFirst("Range"); int from=r==null?0:Integer.parseInt(r.replaceAll("\\D","")); if(r!=null) ranges++;
      x.sendResponseHeaders(r==null?200:206,file.length-from); if(cut){cut=false; x.getResponseBody().write(file,from,300000); x.getResponseBody().flush(); try{x.close();}catch(Exception e){} } else { x.getResponseBody().write(file,from,file.length-from); x.close(); } });
    api.createContext("/",x->{ String p=x.getRequestURI().toString(); if(!"Bearer goodkey".equals(x.getRequestHeaders().getFirst("Authorization"))){send(x,401,new byte[0]);return;}
      String r= p.equals("/profile")?"{\"user\":{\"username\":\"jess\"}}"
       : p.equals("/profile/owned-keys?page=1")?"{\"owned_keys\":[{\"id\":5,\"game\":{\"id\":9,\"url\":\"https://x.itch.io/other\"}}]}"
       : p.equals("/profile/owned-keys?page=2")?"{\"owned_keys\":[{\"id\":77,\"game\":{\"id\":42,\"url\":\"https://planet-jem.itch.io/night-runners-private-alpha\"}}]}"
       : p.startsWith("/profile/owned-keys")?"{\"owned_keys\":{}}"
       : p.equals("/games/42/uploads?download_key_id=77")?"{\"uploads\":[{\"id\":1,\"filename\":\"old.zip\",\"size\":5,\"updated_at\":\"2026-04-16T00:00:00Z\",\"traits\":[\"p_windows\"]},{\"id\":2,\"filename\":\"new v3.zip\",\"size\":900000,\"updated_at\":\"2026-12-20T00:00:00Z\",\"traits\":[\"p_windows\"]},{\"id\":3,\"filename\":\"linux.zip\",\"updated_at\":\"2026-12-25T00:00:00Z\",\"traits\":[\"p_linux\"]}]}":null;
      if(p.equals("/uploads/2/download?download_key_id=77")){ x.getResponseHeaders().set("Location",cu+"/f.zip"); send(x,302,new byte[0]); return; }
      if(r==null) send(x,404,new byte[0]); else send(x,200,r.getBytes()); });
    cdn.start(); api.start();
    Itch i=new Itch(au,"goodkey",false);
    ok(i.username().equals("jess"),"account name");
    try{ new Itch(au,"bad",false).username(); ok(false,""); }catch(IOException e){ ok(e.getMessage().contains("didn't accept"),"wrong key explained"); }
    Itch.Upload u=i.latest("alpha"); ok(u.id.equals("2")&&u.keyId.equals("77"),"newest Windows zip found on page 2");
    File d=new File(Files.createTempDirectory("it").toFile(),"alpha.zip");
    i.download(u,d,(x,y)->true); ok(Arrays.equals(Files.readAllBytes(d.toPath()),file)&&ranges==1,"dropped download resumes and matches exactly");
    ok(!leaked,"key is not sent to the file server");
    d.delete(); try{ i.download(u,d,(x,y)->x<200000); ok(false,""); }catch(Core.Cancelled e){ ok(!d.exists(),"stop works"); }
    ranges=0; i.download(u,d,(x,y)->true); ok(ranges==1&&Arrays.equals(Files.readAllBytes(d.toPath()),file),"next try carries on");
    ok(Itch.looksLikeKey("aB3aB3aB3aB3aB3aB3aB3aB3")&&!Itch.looksLikeKey("hello world"),"clipboard check");
    String atom="<?xml version=\"1.0\"?><feed xmlns=\"http://www.w3.org/2005/Atom\"><entry><title>Alpha v3.4.x</title><published>2026-12-28T15:10:25-05:00</published><link rel=\"alternate\" href=\"https://www.kickstarter.com/projects/night-runners/night-runners/posts/1\"/><content type=\"html\">&lt;p&gt;Hello &amp;amp; welcome&lt;/p&gt;</content></entry><entry><title>Bad</title><link href=\"javascript:alert(1)\"/></entry></feed>";
    java.util.List<org.json.JSONObject> k=News.kickstarter(atom); ok(k.size()==1&&k.get(0).getString("text").equals("Hello & welcome"),"Kickstarter feed read, unsafe link dropped");
    java.util.List<org.json.JSONObject> s=News.steam("{\"appnews\":{\"newsitems\":[{\"title\":\"Patch\",\"date\":1767225600,\"url\":\"https://steamstore-a.akamaihd.net/news/externalpost/x/1\",\"contents\":\"[b]Hi[/b] there\"}]}}"); ok(s.get(0).getString("text").equals("Hi there")&&s.get(0).getString("date").startsWith("2026-01-01"),"Steam news read");
    System.out.println(n+" passed"); System.exit(0);
  } }
