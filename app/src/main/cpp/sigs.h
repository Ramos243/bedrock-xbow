// ---------------------------------------------------------------------------------------------
//  sigs.h - everything that is specific to ONE build of libminecraftpe.so.
//
//  Bedrock is closed-source C++ and has no stable API: symbol addresses and struct layouts change on
//  every update. This file is the only place that needs to change per game version. While a value is
//  empty/-1 the bridge reports "not ready" and the xbow never triggers (it does not crash).
//
//  How to fill (arm64-v8a build of the version you play):
//    1. Pull libminecraftpe.so from your own APK, open it in Ghidra/IDA.
//    2. For each function below find it by its behaviour (names via string xrefs), copy 16-24 bytes of
//       its prologue and write them as an IDA-style pattern ("FD 7B ?? A9 ..." with ?? wildcards for
//       bytes that hold immediates / relocations).
//    3. Struct offsets: read them from the disassembly of the getters of the same class.
// ---------------------------------------------------------------------------------------------
#pragma once
#include <cstddef>

namespace sigs {
// Game version these values belong to. Bridge refuses to hook if it does not match the installed one.
constexpr const char* TARGET_VERSION = "";   // FILL: e.g. "1.21.xx.yy" (from PackageInfo.versionName)

// ---- function patterns (IDA style, ?? = wildcard) ----
// Called once per game tick on the game thread with `this` = ClientInstance*.
constexpr const char* TICK                = "";   // FILL: ClientInstance::update / Minecraft::update
// Player-side actions
constexpr const char* SET_ROTATION        = "";   // FILL: Actor::setRot(Vec2 const&)    (or send MovePlayerPacket)
constexpr const char* SELECT_SLOT         = "";   // FILL: Player::setSelectedSlot / Inventory::selectSlot
constexpr const char* USE_ITEM_ON         = "";   // FILL: GameMode::useItemOn / buildBlock(pos, face)
constexpr const char* USE_ITEM            = "";   // FILL: GameMode::useItem
// World queries
constexpr const char* BLOCK_AT            = "";   // FILL: BlockSource::getBlock(BlockPos const&)
constexpr const char* BLOCK_LEGACY_ID     = "";   // FILL: Block::getLegacyBlock()->id / name hash lookup

// ---- struct offsets (-1 = unknown) ----
constexpr ptrdiff_t OFF_CLIENT_LOCAL_PLAYER = -1;  // ClientInstance -> LocalPlayer*
constexpr ptrdiff_t OFF_PLAYER_POS          = -1;  // Actor -> Vec3 position (feet)
constexpr ptrdiff_t OFF_PLAYER_EYE_HEIGHT   = -1;  // or constant 1.62f
constexpr ptrdiff_t OFF_PLAYER_ROT          = -1;  // Actor -> Vec2 {pitch, yaw}
constexpr ptrdiff_t OFF_PLAYER_HEALTH       = -1;  // Actor -> health attribute value
constexpr ptrdiff_t OFF_PLAYER_INVENTORY    = -1;  // Player -> Inventory*
constexpr ptrdiff_t OFF_PLAYER_SELECTED     = -1;  // Player -> selected hotbar slot (int)
constexpr ptrdiff_t OFF_PLAYER_BLOCKSOURCE  = -1;  // Actor -> BlockSource* (Actor::getRegion)
constexpr ptrdiff_t OFF_CLIENT_HITRESULT    = -1;  // ClientInstance/LevelRenderer -> HitResult {type, BlockPos, face}
constexpr ptrdiff_t OFF_CLIENT_SCREEN_OPEN  = -1;  // ClientInstance -> "has active screen" flag / screen stack size
constexpr ptrdiff_t OFF_INV_SLOT_STRIDE     = -1;  // sizeof(ItemStack)
constexpr ptrdiff_t OFF_INV_SLOTS           = -1;  // Inventory container -> ItemStack array
constexpr ptrdiff_t OFF_ITEMSTACK_ITEM      = -1;  // ItemStack -> Item*
constexpr ptrdiff_t OFF_ITEM_ID             = -1;  // Item -> short id
}  // namespace sigs
