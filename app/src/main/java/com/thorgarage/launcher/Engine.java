package com.thorgarage.launcher;

import android.content.Context;
import android.net.Uri;

import androidx.appcompat.app.AppCompatActivity;

import com.winlator.cmod.box64.Box64Preset;
import com.winlator.cmod.container.Container;
import com.winlator.cmod.container.ContainerManager;
import com.winlator.cmod.contents.AdrenotoolsManager;
import com.winlator.cmod.contents.ContentsManager;
import com.winlator.cmod.core.Callback;
import com.winlator.cmod.core.DefaultVersion;
import com.winlator.cmod.core.OpenGLDriverDefaults;
import com.winlator.cmod.core.WineInfo;
import com.winlator.cmod.fexcore.FEXCorePreset;
import com.winlator.cmod.xenvironment.ImageFs;
import com.winlator.cmod.xenvironment.ImageFsInstaller;

import org.json.JSONObject;

import java.io.File;

/** Sets up the built-in Winlator engine, so nobody has to open it or make a container by hand. */
final class Engine {
    static final String CONTAINER = "Night-Runners";
    /** 0-100 while setting up, or -1. */
    static volatile int progress = -1;
    static volatile String error = "";
    private Engine() {}

    static boolean filesReady(Context c) {
        ImageFs fs = ImageFs.find(c);
        return fs.isValid() && fs.getVersion() >= ImageFsInstaller.LATEST_VERSION;
    }

    /** Our container's number, or 0. */
    static int container(Context c) {
        for (Container x : new ContainerManager(c).getContainers()) if (CONTAINER.equals(x.getName())) return x.id;
        return 0;
    }

    static boolean ready(Context c) { return filesReady(c) && container(c) > 0; }

    /** Call on the main thread. Does only what's missing, so it also repairs a half-finished setup. */
    static void setUp(final AppCompatActivity a, final Runnable changed) {
        if (progress >= 0) return;
        error = "";
        progress = 0;
        if (filesReady(a)) { makeContainer(a, changed); return; }
        if (!new File(ImageFs.find(a).getRootDir(), "usr").isDirectory() && a.getFilesDir().getUsableSpace() < 3200L * 1024 * 1024) {
            fail("Setup needs about 3 GB. Free up some space, then try again.", changed);
            return;
        }
        ImageFsInstaller.installFromAssetsSilently(a, new ImageFsInstaller.InstallationProgressListener() {
            @Override public void onProgress(int p) { progress = Math.min(97, p); changed.run(); }
            @Override public void onFinished(boolean ok) {
                if (ok) makeContainer(a, changed);
                else fail("Setup couldn't unpack. Free up about 3 GB, then try again.", changed);
            }
        });
    }

    private static void fail(String why, Runnable changed) { progress = -1; error = why; changed.run(); }

    /** The same settings Winlator's own first-run screen uses, plus a name we can find again. */
    private static void makeContainer(final AppCompatActivity a, final Runnable changed) {
        if (container(a) > 0) { progress = -1; changed.run(); return; }
        progress = 98;
        changed.run();
        try {
            ContentsManager contents = new ContentsManager(a);
            contents.syncContents();
            String wine = WineInfo.MAIN_WINE_VERSION.identifier();
            boolean arm = WineInfo.fromIdentifier(a, contents, wine).isArm64EC();
            JSONObject d = new JSONObject();
            d.put("name", CONTAINER);
            d.put("screenSize", Container.DEFAULT_SCREEN_SIZE);
            d.put("envVars", Container.DEFAULT_ENV_VARS);
            d.put("graphicsDriver", Container.DEFAULT_GRAPHICS_DRIVER);
            d.put("graphicsDriverConfig", Container.DEFAULT_GRAPHICSDRIVERCONFIG);
            d.put("rendererNative", false);
            d.put("rendererPresentMode", "fifo");
            d.put("dxwrapper", Container.DEFAULT_DXWRAPPER);
            d.put("dxwrapperConfig", Container.DEFAULT_DXWRAPPERCONFIG);
            d.put("audioDriver", Container.DEFAULT_AUDIO_DRIVER);
            d.put("emulator", arm ? "FEXCore" : "Box64");
            d.put("wincomponents", Container.DEFAULT_WINCOMPONENTS);
            d.put("drives", Container.DEFAULT_DRIVES);
            d.put("box64Version", arm ? DefaultVersion.WOWBOX64 : DefaultVersion.BOX64);
            d.put("box64Preset", Box64Preset.COMPATIBILITY);
            d.put("fexcoreVersion", DefaultVersion.FEXCORE);
            d.put("fexcorePreset", FEXCorePreset.INTERMEDIATE);
            d.put("wineVersion", wine);
            OpenGLDriverDefaults.initialize(a, d);
            new ContainerManager(a).createContainerAsync(d, contents, new Callback<Container>() { @Override public void call(Container made) {
                if (made == null) {
                    ImageFs.find(a).getImgVersionFile().delete(); // unpack everything again next time, in case it was cut short
                    fail("Setup couldn't finish. Free up some space, then try again.", changed);
                }
                else { progress = -1; changed.run(); }
            } });
        } catch (Exception e) { fail("Setup stopped: " + e.getMessage(), changed); }
    }

    /** Drivers that can really be used on this device: its own, the one in the APK, and any that were added. */
    static org.json.JSONArray drivers(Context c) {
        AdrenotoolsManager m = new AdrenotoolsManager(c);
        org.json.JSONArray all = new org.json.JSONArray().put("System");
        if (m.isFromResources(DefaultVersion.WRAPPER_ADRENO)) all.put(DefaultVersion.WRAPPER_ADRENO);
        for (String id : m.enumarateInstalledDrivers()) all.put(id);
        return all;
    }

    /** Returns the installed driver's name, or "" if the zip isn't a driver. */
    static String installDriver(Context c, File zip) {
        String id = new AdrenotoolsManager(c).installDriver(Uri.fromFile(zip));
        return id == null ? "" : id;
    }
}
