# Bedrock Xbow

Client for Minecraft Bedrock (Android, arm64): Click GUI (Arsenal "Crimson Glass" theme) + port of the
Java client's **Xbow Cart** (rail > TNT minecart > slab > extender > fire > crossbow shot).

Activation (Trigger = Rail): hold a rail and aim at the floor. The xbow runs and the GUI opens.
Trigger = Button: EXECUTAR button in the GUI (mobile has no keybinds).

## Layout
- `core/`  pure Java: module, settings, state machine, ballistics. `gradle :core:sim` runs it against a fake world.
- `app/`   Android: `ClickGuiView` (GUI), `Loader` (entry point), JNI bridge in `src/main/cpp`.
- `app/src/main/cpp/sigs.h`  the only file tied to a game version (patterns + struct offsets). **Needs filling.**
- `tools/patch_apk.py`  injects dex + .so into your own Minecraft APK and re-signs it.

## CI
Every push builds `BedrockXbow-client-debug` (APK). To also get a patched Minecraft, add the repo secret
`BASE_APK_URL` (direct link to your own full Bedrock arm64 APK) and the workflow uploads `Minecraft-xbow-patched`.

## Status
GUI, state machine and settings: done. Game bridge: scanner + hook plumbing done, version-specific values in
`sigs.h` are empty, so on device the client loads, shows the GUI and stays inert until they are filled.
