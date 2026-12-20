# Known Issues & Limitations — Still Watching Core V1.1.0

Only substantiated remaining limitations are listed below.

1. **Exact Version Guard on Stare Equipment Cache Mitigation:**
   `LurkerEquipmentMixinPlugin` intentionally activates only when Forge `47.4.29` and Midnight Lurker `3.3.7` are both detected. Using different versions of Forge or Midnight Lurker disables the mitigation with a warning log rather than risking incompatible bytecode injection.

2. **Third-Party Upstream Mod Issues (Out of Scope):**
   - *Towns and Towers `1.12`*: Legacy Allay listener payloads remain an upstream issue in Towns and Towers. A separate private local repair utility is kept under `tools/TownsAndTowersListenerRepair.java` and is **not** bundled in the mod JAR.
   - *The Man from the Fog*: Upstream invalid animation filename warnings are not patched by Still Watching Core.
   - *TZP*: Missing upstream sound asset warnings are not patched by Still Watching Core.

3. **Removed Disputed Compatibility Packs (Since V1.0.1):**
   The 17 disputed C4 (`c4_valhelsia`) and C5 (`c5_anomaly`) compatibility resources omitted in V1.0.1 remain omitted in V1.1.0 pending rights-holder authorization.

4. **Minecraft 1.20.1 Deprecation Warnings During Compilation:**
   Compiling with Java 17 produces 77 deprecation/removal warnings (primarily `new ResourceLocation(...)` and `FMLJavaModLoadingContext.get()`), which are standard for Forge `1.20.1` APIs and do not indicate runtime defects.

5. **Downgrade to 1.0.x:**
   Returning a `1.1.0` world to `1.0.0` or `1.0.1` requires restoring a pre-upgrade world backup to avoid losing awareness of the 128 new quests.
