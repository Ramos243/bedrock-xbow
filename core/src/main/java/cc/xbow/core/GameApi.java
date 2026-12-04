package cc.xbow.core;

/**
 * Everything the client needs from the game. On device this is backed by the native bridge
 * (hooks into libminecraftpe.so); in tests it is a fake world.
 */
public interface GameApi {
    boolean ready();                       // in a world, local player valid
    boolean alive();
    boolean screenOpen();                  // any game UI (inventory, chat, pause) open
    long tick();                           // monotonically increasing game tick

    Vec3 eye();
    float yaw();
    float pitch();
    Vec3 feet();

    Hit crosshair();                       // block under the crosshair or null
    ItemKind[] hotbar();                   // 9 slots
    int selectedSlot();
    void selectSlot(int slot);

    BlockKind blockAt(BlockPos p);
    boolean tntCartAt(BlockPos p);

    /** Rotation sent to the server. silent=true keeps the camera still. */
    void setRotation(float yaw, float pitch, boolean silent);

    /** Use the selected item on a block face (place block / rail / minecart / flint). */
    boolean useOnBlock(BlockPos pos, Face face);
    /** Use the selected item in the air (crossbow release). */
    boolean useItem();
    boolean isUsingItem();
}
