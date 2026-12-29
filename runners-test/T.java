import com.thorgarage.launcher.Core;
import java.io.*; import java.util.*; import java.util.zip.*; import java.nio.file.*;
public class T {
  static int n; static void ok(boolean b,String m){ if(!b) throw new AssertionError(m); n++; System.out.println("ok  "+m);}
  static void zip(File f,String... e) throws Exception { try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(f))){ for(String s:e){ String[] p=s.split("\\|",2); z.putNextEntry(new ZipEntry(p[0])); if(p.length>1) z.write(p[1].getBytes()); z.closeEntry(); } } }
  // ---- copied from Winlator Ludashi: StringUtils, Shortcut, getWineStartCommand, config parsers
  static String unescape(String path){ return path.replaceAll("\\\\([^\\\\]+)", "$1").replaceAll("\\\\([^\\\\]+)", "$1").replaceAll("\\\\\\\\", "\\\\").trim(); }
  static String escapeDOSPath(String p){ return p.replace("\\","\\\\").replace(" ","\\ "); }
  static Map<String,String> extra=new HashMap<>(); static String path;
  static void parse(String txt){ extra.clear(); String sec="",ex=""; for(String line:txt.split("\n")){ line=line.trim(); if(line.isEmpty()||line.startsWith("#"))continue; if(line.startsWith("["))sec=line.substring(1,line.indexOf("]")); else { int i=line.indexOf("="); if(i==-1)continue; String k=line.substring(0,i),v=line.substring(i+1); if(sec.equals("Desktop Entry")){ if(k.equals("Exec"))ex=v; } else if(sec.equals("Extra Data")) extra.put(k,v);} } path=ex.contains("wine ")?unescape(ex.substring(ex.lastIndexOf("wine ")+4)):ex; }
  static String command(){ String a=" "+extra.get("execArgs"); String full=path.replace("\"",""); String dir=full.substring(0,full.lastIndexOf('/')),file=full.substring(full.lastIndexOf('/')+1); int dot=file.lastIndexOf("."); int sp=dot!=-1?file.indexOf(" ",dot):-1; if(sp!=-1){a=file.substring(sp+1)+a;file=file.substring(0,sp);} return "winhandler.exe /dir "+escapeDOSPath(dir)+" \""+file+"\""+a; }
  static Map<String,String> kv(String c,String d){ Map<String,String> m=new HashMap<>(); for(String e:c.split(d)){ int i=e.indexOf('='); m.put(e.substring(0,i),e.substring(i+1)); } return m; }
  public static void main(String[] x) throws Exception {
    File t=Files.createTempDirectory("tg").toFile(); Core.Progress go=(a,b)->true;
    File az=new File(t,"nr v2.83.zip"); String A="NIGHT-RUNNERS PRIVATE ALPHA";
    zip(az,"NR (2.83)/","NR (2.83)/UnityCrashHandler64.exe|x","NR (2.83)/"+A+".exe|exe","NR (2.83)/UnityPlayer.dll|x","NR (2.83)/"+A+"_Data/globalgamemanagers|\0\0\0\0002021.3.16f1\0","NR (2.83)/"+A+"_Data/Managed/Assembly-CSharp.dll|x");
    ok(Core.kindOfZip(az).equals("alpha"),"alpha recognised from exe inside zip");
    File target=new File(t,"games/alpha"); target.getParentFile().mkdirs();
    Core.Game g=Core.install(az,target,go);
    ok(g.exe.equals(A+".exe")&&g.dir.equals(target),"wrapper folder removed, crash handler ignored");
    ok(g.unity.equals("2021.3.16f1")&&g.backend.equals("Mono"),"Unity version and Mono detected");
    ok(target.getParentFile().list().length==1,"no temp folders left");
    File pz=new File(t,"p.zip"); zip(pz,"NIGHT-RUNNERS PROLOGUE.exe|new","GameAssembly.dll|x","NIGHT-RUNNERS PROLOGUE_Data/data.unity3d|UnityFS\0\0005.x.x\0002022.3.5f1\0");
    ok(Core.kindOfZip(pz).equals("prologue"),"prologue recognised");
    g=Core.install(pz,new File(t,"games/prologue"),go); ok(g.backend.equals("IL2CPP")&&g.unity.equals("2022.3.5f1"),"IL2CPP detected, flat zip works");
    File bad=new File(t,"bad.zip"); zip(bad,"readme.txt|x"); try{Core.kindOfZip(bad);ok(false,"");}catch(IOException e){ok(true,"zip without exe refused");}
    File evil=new File(t,"evil.zip"); zip(evil,"../../evil.exe|x"); try{Core.install(evil,target,go);ok(false,"");}catch(IOException e){ok(e.getMessage().contains("unsafe"),"unsafe zip path refused");}
    ok(new File(target,A+".exe").isFile(),"existing copy survives failed import");
    try{Core.install(az,target,(a,b)->false);ok(false,"");}catch(Core.Cancelled e){ok(new File(target,A+".exe").isFile()&&target.getParentFile().list().length==2,"existing copy survives cancel, temp cleaned");}
    zip(az,A+".exe|updated",A+"_Data/level0|x"); Core.install(az,target,go); ok(new String(Files.readAllBytes(new File(target,A+".exe").toPath())).equals("updated")&&!new File(target,"UnityPlayer.dll").exists(),"update replaces old files");
    for(String drv:new String[]{"turnip27.0.0","System","Turnip v26 R8"}) {
      Core.Settings s=new Core.Settings(); s.driver=drv; s.fps=40; s.extraArgs="-force-d3d11"; // Model Android paths even when running on a Windows development host.
      String androidPath="/storage/emulated/0/ThorGarage/games/alpha/"+A+".exe";
      File exe=new File(androidPath) {
        @Override public String getAbsolutePath(){ return androidPath; }
      };
      String txt=Core.shortcut("Night-Runners Private Alpha",exe,1,s,"3,4,5,6,7"); parse(txt);
      ok(path.replace("\"","").equals(androidPath),"Winlator reads exe path ("+drv+")");
      ok(kv(extra.get("graphicsDriverConfig"),";").get("version").equals(drv),"driver arrives as "+drv);
      ok(kv(extra.get("dxwrapperConfig"),",").get("framerate").equals("40"),"frame cap arrives");
      if(drv.equals("System")) System.out.println("\n"+txt+"\n"+command()+"\n");
      ok(command().equals("winhandler.exe /dir /storage/emulated/0/ThorGarage/games/alpha \""+A+".exe\" -screen-width 1280 -screen-height 720 -screen-fullscreen 1 -force-d3d11"),"launch command correct"); }
    ok(!Core.pathIsLaunchable("/s/NR (1)/a.exe")&&Core.pathIsLaunchable("/s/Night Runners/a b.exe"),"awkward folder names caught");
    Core.Settings e=new Core.Settings(); e.preset="EXTREME"; e.frameGen=true; e.sharpen=true; parse(Core.shortcut("x",new File("/s/a.exe"),1,e,""));
    ok(extra.get("fexcorePreset").equals("EXTREME")&&extra.get("box64Preset").equals("PERFORMANCE"),"Extreme falls back for Box64");
    ok(extra.get("frameGen").equals("1")&&extra.get("frameGenEngine").equals("wfg")&&extra.get("rendererNative").equals("0"),"frame generation gets its renderer");
    ok(extra.get("sharpnessEffect").equals("CAS"),"sharpening arrives");
    File ex=new File(target,A+".exe"), bc=new File(target,A+"_Data/boot.config"); String orig="wait-for-native-debugger=0\r\ngfx-enable-gfx-jobs=0\r\n"; Files.write(bc.toPath(),orig.getBytes());
    Core.setThreads(ex,true); Core.setThreads(ex,true); String on=new String(Files.readAllBytes(bc.toPath())); ok(on.contains("gfx-enable-gfx-jobs=1")&&!on.contains("jobs=0"),"threaded rendering on");
    Core.setThreads(ex,false); ok(new String(Files.readAllBytes(bc.toPath())).equals(orig),"original game setting restored exactly");
    System.out.println(n+" passed");
  } }
