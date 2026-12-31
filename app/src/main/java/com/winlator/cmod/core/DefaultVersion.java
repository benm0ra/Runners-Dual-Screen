package com.winlator.cmod.core;

public abstract class DefaultVersion {
    public static final String BOX64 = "0.4.5";
    public static final String WOWBOX64 = "0.4.2";
    public static final String FEXCORE = "2611";
    public static final String WRAPPER = "System";
    public static final String WRAPPER_ADRENO = "turnip27.0.0";
    public static final String DXVK = isMali() ? "1.10.3" : "2.3.1";
    public static final String D8VK = "1.0";
    public static final String VKD3D = "None";

    /**
     * Asks Android's settings, not the graphics driver. This runs while the app draws its very first screen, and opening
     * Vulkan at the same moment could leave both waiting for each other.
     */
    private static boolean isMali() {
        try {
            java.lang.reflect.Method get = Class.forName("android.os.SystemProperties").getMethod("get", String.class);
            for (String key : new String[] {"ro.hardware.egl", "ro.hardware.vulkan"})
                if (String.valueOf(get.invoke(null, key)).toLowerCase(java.util.Locale.ROOT).contains("mali")) return true;
        } catch (Exception | LinkageError ignored) {} // most devices this runs on aren't Mali
        return false;
    }
}
