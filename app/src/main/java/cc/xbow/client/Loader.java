package cc.xbow.client;

import android.app.Activity;
import android.util.Log;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import cc.xbow.core.XbowCartModule;
import cc.xbow.core.XbowCartState;

/**
 * Entry point. The APK patcher inserts a call to {@link #init(Activity)} at the end of the game's
 * MainActivity.onCreate. The native tick hook calls {@link #onGameTick()} on the game thread.
 */
public final class Loader {
    private static final String TAG = "BedrockXbow";
    static final XbowCartModule XBOW = new XbowCartModule();
    static final NativeGameApi GAME = new NativeGameApi();
    private static volatile boolean nativeOk;
    private static volatile String status = "iniciando";
    private static ClickGuiView gui;
    private static Activity activity;
    private static boolean autoOpened;

    private Loader() {}

    public static void init(final Activity a) {
        if (activity != null) return;
        activity = a;
        XBOW.log = s -> { Log.i(TAG, s); status = s; };
        a.runOnUiThread(() -> {
            gui = new ClickGuiView(a, XBOW);
            FrameLayout root = a.findViewById(android.R.id.content);
            root.addView(gui, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        });
        // native side starts on a worker thread: signature scan can take a moment
        new Thread(() -> {
            nativeOk = NativeBridge.load() && NativeBridge.nInit();
            status = nativeOk ? (NativeBridge.nHooksReady() ? "hooks ok" : "hooks pendentes (sigs.h)") : "bridge nativa indisponivel";
            Log.i(TAG, status);
            XBOW.setEnabled(true);
        }, "xbow-init").start();
    }

    /** Called from the native tick hook (game thread). */
    public static void onGameTick() {
        try {
            XBOW.onTick(GAME);
            if (!autoOpened && XBOW.state() != XbowCartState.IDLE && gui != null) {
                autoOpened = true;
                gui.post(() -> gui.setOpen(true));      // trigger fired: show the GUI
            }
            if (XBOW.state() == XbowCartState.IDLE) autoOpened = false;
            if (gui != null) gui.postInvalidate();
        } catch (Throwable t) {
            Log.e(TAG, "tick", t);
        }
    }

    static String status() { return status; }
    static boolean nativeOk() { return nativeOk; }
}
