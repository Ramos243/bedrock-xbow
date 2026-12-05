// libxbowbridge.so - JNI bridge between the Java client (cc.xbow.*) and libminecraftpe.so.
// All game-version-specific data lives in sigs.h. Unresolved entries make every query return
// "not ready", so the Java side stays inert instead of crashing the game.
#include <jni.h>
#include <android/log.h>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <string>
#include <type_traits>
#include <vector>
#include <atomic>
#include "shadowhook.h"
#include "sigs.h"

#define TAG "xbowbridge"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {

JavaVM* g_vm = nullptr;
jclass g_loader = nullptr;
jmethodID g_onTick = nullptr;

std::atomic<void*> g_client{nullptr};        // ClientInstance* captured from the tick hook
std::atomic<int64_t> g_tick{0};
std::atomic<bool> g_hooked{false};

struct Region { uintptr_t begin, end; };

// -------------------------------------------------------------------- module / signature scanning
std::vector<Region> executable_regions(const char* lib) {
    std::vector<Region> out;
    FILE* f = fopen("/proc/self/maps", "r");
    if (!f) return out;
    char line[512];
    while (fgets(line, sizeof line, f)) {
        if (!strstr(line, lib)) continue;
        uintptr_t b, e; char perms[8];
        if (sscanf(line, "%lx-%lx %7s", &b, &e, perms) == 3 && perms[0] == 'r' && perms[2] == 'x') out.push_back({b, e});
    }
    fclose(f);
    return out;
}

struct Pattern { std::vector<uint8_t> bytes; std::vector<bool> mask; };

bool parse_pattern(const char* s, Pattern& p) {
    p.bytes.clear(); p.mask.clear();
    if (!s || !*s) return false;
    while (*s) {
        while (*s == ' ') ++s;
        if (!*s) break;
        if (s[0] == '?') { p.bytes.push_back(0); p.mask.push_back(false); s += (s[1] == '?') ? 2 : 1; continue; }
        unsigned v; if (sscanf(s, "%2x", &v) != 1) return false;
        p.bytes.push_back((uint8_t) v); p.mask.push_back(true); s += 2;
    }
    return !p.bytes.empty();
}

uintptr_t scan(const std::vector<Region>& regs, const char* pattern) {
    Pattern p;
    if (!parse_pattern(pattern, p)) return 0;
    const size_t n = p.bytes.size();
    for (const Region& r : regs) {
        for (uintptr_t a = r.begin; a + n <= r.end; a += 4) {          // arm64 instructions are 4-byte aligned
            const uint8_t* m = reinterpret_cast<const uint8_t*>(a);
            size_t i = 0;
            while (i < n && (!p.mask[i] || m[i] == p.bytes[i])) ++i;
            if (i == n) return a;
        }
    }
    return 0;
}

// -------------------------------------------------------------------- resolved functions
using SetRotFn      = void (*)(void* actor, const float* pitchYaw);
using SelectSlotFn  = void (*)(void* player, int slot);
using UseItemOnFn   = bool (*)(void* gameMode, void* stack, const int* pos, uint8_t face, const float* click);
using UseItemFn     = bool (*)(void* gameMode, void* stack);
using BlockAtFn     = void* (*)(void* blockSource, const int* pos);
using TickFn        = void (*)(void* self);

SetRotFn     p_setRot     = nullptr;
SelectSlotFn p_selectSlot = nullptr;
UseItemOnFn  p_useItemOn  = nullptr;
UseItemFn    p_useItem    = nullptr;
BlockAtFn    p_blockAt    = nullptr;
TickFn       orig_tick    = nullptr;

template <typename T> T* fieldPtr(void* base, ptrdiff_t off) { return reinterpret_cast<T*>(reinterpret_cast<uintptr_t>(base) + off); }
template <typename T> T field(void* base, ptrdiff_t off) { return *fieldPtr<T>(base, off); }

void* local_player() {
    void* c = g_client.load();
    if (!c || sigs::OFF_CLIENT_LOCAL_PLAYER < 0) return nullptr;
    return field<void*>(c, sigs::OFF_CLIENT_LOCAL_PLAYER);
}

void tick_hook(void* self) {
    SHADOWHOOK_STACK_SCOPE();
    SHADOWHOOK_CALL_PREV(tick_hook, self);
    g_client.store(self);
    g_tick.fetch_add(1);
    if (!g_vm || !g_loader || !g_onTick) return;
    JNIEnv* env = nullptr;
    bool attached = false;
    if (g_vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        if (g_vm->AttachCurrentThread(&env, nullptr) != JNI_OK) return;
        attached = true;
    }
    env->CallStaticVoidMethod(g_loader, g_onTick);
    if (env->ExceptionCheck()) env->ExceptionClear();
    (void) attached;   // the game thread stays attached for the process lifetime
}

}  // namespace

// ===================================================================================== JNI
extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    g_vm = vm;
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    jclass c = env->FindClass("cc/xbow/client/Loader");
    if (c) {
        g_loader = reinterpret_cast<jclass>(env->NewGlobalRef(c));
        g_onTick = env->GetStaticMethodID(c, "onGameTick", "()V");
    }
    return JNI_VERSION_1_6;
}

#define JNI(ret, name) extern "C" JNIEXPORT ret JNICALL Java_cc_xbow_client_NativeBridge_##name

JNI(jboolean, nInit)(JNIEnv*, jclass) {
    shadowhook_init(SHADOWHOOK_MODE_SHARED, false);
    auto regs = executable_regions("libminecraftpe.so");
    if (regs.empty()) { LOGE("libminecraftpe.so not mapped"); return JNI_FALSE; }

    if (sigs::TICK[0]) {
        uintptr_t a = scan(regs, sigs::TICK);
        if (a) {
            void* stub = shadowhook_hook_func_addr(reinterpret_cast<void*>(a), reinterpret_cast<void*>(tick_hook), nullptr);
            g_hooked = stub != nullptr;
            LOGI("tick hook %s @ %p", g_hooked ? "ok" : "FAILED", reinterpret_cast<void*>(a));
        } else LOGE("TICK signature not found (wrong game version?)");
    } else LOGI("sigs.h not filled: bridge idle");

    auto bind = [&](const char* sig, auto& fn) { if (sig[0]) fn = reinterpret_cast<std::remove_reference_t<decltype(fn)>>(scan(regs, sig)); };
    bind(sigs::SET_ROTATION, p_setRot);
    bind(sigs::SELECT_SLOT, p_selectSlot);
    bind(sigs::USE_ITEM_ON, p_useItemOn);
    bind(sigs::USE_ITEM, p_useItem);
    bind(sigs::BLOCK_AT, p_blockAt);
    return JNI_TRUE;
}

JNI(jboolean, nHooksReady)(JNIEnv*, jclass) { return g_hooked.load(); }

JNI(jboolean, nReady)(JNIEnv*, jclass) {
    return g_hooked.load() && local_player() != nullptr && sigs::OFF_PLAYER_POS >= 0 && sigs::OFF_PLAYER_ROT >= 0;
}
JNI(jboolean, nAlive)(JNIEnv*, jclass) {
    void* p = local_player();
    if (!p || sigs::OFF_PLAYER_HEALTH < 0) return JNI_FALSE;
    return field<float>(p, sigs::OFF_PLAYER_HEALTH) > 0.f;
}
JNI(jboolean, nScreenOpen)(JNIEnv*, jclass) {
    void* c = g_client.load();
    if (!c || sigs::OFF_CLIENT_SCREEN_OPEN < 0) return JNI_TRUE;          // unknown => treat as "screen open" (stay inert)
    return field<uint8_t>(c, sigs::OFF_CLIENT_SCREEN_OPEN) != 0;
}
JNI(jlong, nTick)(JNIEnv*, jclass) { return g_tick.load(); }

static jfloatArray vec3(JNIEnv* env, float x, float y, float z) {
    jfloatArray a = env->NewFloatArray(3);
    float v[3] = {x, y, z};
    env->SetFloatArrayRegion(a, 0, 3, v);
    return a;
}
JNI(jfloatArray, nFeet)(JNIEnv* env, jclass) {
    void* p = local_player();
    if (!p || sigs::OFF_PLAYER_POS < 0) return vec3(env, 0, 0, 0);
    const float* v = fieldPtr<float>(p, sigs::OFF_PLAYER_POS);
    return vec3(env, v[0], v[1], v[2]);
}
JNI(jfloatArray, nEye)(JNIEnv* env, jclass) {
    void* p = local_player();
    if (!p || sigs::OFF_PLAYER_POS < 0) return vec3(env, 0, 0, 0);
    const float* v = fieldPtr<float>(p, sigs::OFF_PLAYER_POS);
    float eh = sigs::OFF_PLAYER_EYE_HEIGHT >= 0 ? field<float>(p, sigs::OFF_PLAYER_EYE_HEIGHT) : 1.62f;
    return vec3(env, v[0], v[1] + eh, v[2]);
}
JNI(jfloat, nYaw)(JNIEnv*, jclass) {
    void* p = local_player();
    return (p && sigs::OFF_PLAYER_ROT >= 0) ? field<float>(p, sigs::OFF_PLAYER_ROT + 4) : 0.f;
}
JNI(jfloat, nPitch)(JNIEnv*, jclass) {
    void* p = local_player();
    return (p && sigs::OFF_PLAYER_ROT >= 0) ? field<float>(p, sigs::OFF_PLAYER_ROT) : 0.f;
}

JNI(jintArray, nCrosshair)(JNIEnv* env, jclass) {
    void* c = g_client.load();
    if (!c || sigs::OFF_CLIENT_HITRESULT < 0) return nullptr;
    // HitResult layout assumed: int type(0=none,1=tile,...), int x,y,z, uint8 face  (FILL: verify in disassembly)
    const int32_t* h = fieldPtr<int32_t>(c, sigs::OFF_CLIENT_HITRESULT);
    if (h[0] != 1) return nullptr;
    jint out[4] = {h[1], h[2], h[3], static_cast<jint>(*reinterpret_cast<const uint8_t*>(h + 4))};
    jintArray a = env->NewIntArray(4);
    env->SetIntArrayRegion(a, 0, 4, out);
    return a;
}

JNI(jintArray, nHotbar)(JNIEnv* env, jclass) {
    jint out[9] = {0};
    void* p = local_player();
    if (p && sigs::OFF_PLAYER_INVENTORY >= 0 && sigs::OFF_INV_SLOTS >= 0 && sigs::OFF_INV_SLOT_STRIDE > 0 &&
        sigs::OFF_ITEMSTACK_ITEM >= 0 && sigs::OFF_ITEM_ID >= 0) {
        void* inv = field<void*>(p, sigs::OFF_PLAYER_INVENTORY);
        uint8_t* slots = inv ? field<uint8_t*>(inv, sigs::OFF_INV_SLOTS) : nullptr;
        for (int i = 0; slots && i < 9; i++) {
            void* item = field<void*>(slots + i * sigs::OFF_INV_SLOT_STRIDE, sigs::OFF_ITEMSTACK_ITEM);
            if (!item) continue;
            short id = field<short>(item, sigs::OFF_ITEM_ID);
            // FILL: map Bedrock item ids -> ItemKind ordinals (RAIL=1, TNT_MINECART=2, WOODEN_SLAB=3, WOOD_BLOCK=4,
            //       FLINT_AND_STEEL=5, FIRE_CHARGE=6, LAVA_BUCKET=7, BUCKET=8, CROSSBOW_LOADED=9, CROSSBOW_EMPTY=10, OTHER=11)
            (void) id;
        }
    }
    jintArray a = env->NewIntArray(9);
    env->SetIntArrayRegion(a, 0, 9, out);
    return a;
}

JNI(jint, nSelectedSlot)(JNIEnv*, jclass) {
    void* p = local_player();
    return (p && sigs::OFF_PLAYER_SELECTED >= 0) ? field<int>(p, sigs::OFF_PLAYER_SELECTED) : 0;
}
JNI(void, nSelectSlot)(JNIEnv*, jclass, jint slot) {
    void* p = local_player();
    if (p && p_selectSlot) p_selectSlot(p, slot);
}

JNI(jint, nBlockAt)(JNIEnv*, jclass, jint x, jint y, jint z) {
    void* p = local_player();
    if (!p || !p_blockAt || sigs::OFF_PLAYER_BLOCKSOURCE < 0) return 7;   // BlockKind.OTHER
    int pos[3] = {x, y, z};
    void* block = p_blockAt(field<void*>(p, sigs::OFF_PLAYER_BLOCKSOURCE), pos);
    (void) block;   // FILL: map block -> BlockKind ordinal (AIR=0, RAIL=1, SLAB=2, WOOD=3, FIRE=4, LAVA=5, SOLID=6, OTHER=7)
    return 7;
}
JNI(jboolean, nTntCartAt)(JNIEnv*, jclass, jint, jint, jint) {
    return JNI_FALSE;   // FILL: iterate the dimension's entity list for a minecart_tnt inside the cell
}

JNI(void, nSetRotation)(JNIEnv*, jclass, jfloat yaw, jfloat pitch, jboolean silent) {
    void* p = local_player();
    if (!p || !p_setRot) return;
    float rot[2] = {pitch, yaw};
    // silent=true: should only alter the rotation carried by the outgoing MovePlayerPacket (FILL: hook the packet
    // builder); until then both modes write the actor rotation.
    (void) silent;
    p_setRot(p, rot);
}
JNI(jboolean, nUseOnBlock)(JNIEnv*, jclass, jint x, jint y, jint z, jint face) {
    void* c = g_client.load();
    if (!c || !p_useItemOn) return JNI_FALSE;
    int pos[3] = {x, y, z};
    float click[3] = {0.5f, 0.5f, 0.5f};
    (void) pos; (void) click; (void) face;
    // FILL: GameMode* from LocalPlayer, ItemStack* of the selected slot, then p_useItemOn(gm, stack, pos, face, click)
    return JNI_FALSE;
}
JNI(jboolean, nUseItem)(JNIEnv*, jclass) { return JNI_FALSE; /* FILL: GameMode::useItem(stack) */ }
JNI(jboolean, nIsUsingItem)(JNIEnv*, jclass) { return JNI_FALSE; }
