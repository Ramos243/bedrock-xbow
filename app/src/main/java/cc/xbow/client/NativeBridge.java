package cc.xbow.client;

/** JNI surface implemented in libxbowbridge.so (hooks into libminecraftpe.so). */
final class NativeBridge {
    private static boolean loaded;

    static synchronized boolean load() {
        if (loaded) return true;
        try { System.loadLibrary("xbowbridge"); loaded = true; } catch (Throwable t) { loaded = false; }
        return loaded;
    }

    static native boolean nInit();            // resolves signatures + installs the tick hook
    static native boolean nHooksReady();
    static native boolean nReady();
    static native boolean nAlive();
    static native boolean nScreenOpen();
    static native long nTick();
    static native float[] nEye();             // x,y,z
    static native float[] nFeet();
    static native float nYaw();
    static native float nPitch();
    static native int[] nCrosshair();         // {x,y,z,face} or null
    static native int[] nHotbar();            // 9 item kinds (ordinal of ItemKind)
    static native int nSelectedSlot();
    static native void nSelectSlot(int slot);
    static native int nBlockAt(int x, int y, int z);   // ordinal of BlockKind
    static native boolean nTntCartAt(int x, int y, int z);
    static native void nSetRotation(float yaw, float pitch, boolean silent);
    static native boolean nUseOnBlock(int x, int y, int z, int face);
    static native boolean nUseItem();
    static native boolean nIsUsingItem();
}
