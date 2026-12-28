package com.banglaclient.appexec;

public class BanglaClientExec {
    public static native boolean prepareEgl(String eglPath, boolean useBypass, boolean useGles, int glesVersion);
    public static native void setDisplayParams(int width, int height, float hz);
    public static native void configureCustomVulkanDriver(String libraryName, String librarySearchPath);
    public static native void setQglConfigPath(String configPath);
    public static native void preloadVulkan();
    public static native void setNativeLibraryDir(String dir);
    public static native void setUseBigCoreAffinity(boolean enable);
}
