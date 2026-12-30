# Known Issues & Limitations — Still Watching Core V1.1.1

Only substantiated remaining limitations are listed below.

1. **Exact-Version Guard on Stare Equipment Cache Mitigation:**
   `LurkerEquipmentMixinPlugin` activates only when Forge `47.4.32` and Midnight Lurker `3.3.7` are both detected and the expected bytecode/handler checks pass. Unknown, mismatched, or malformed environments fail closed with a warning rather than risking incompatible bytecode injection.

2. **Third-Party Upstream Mod Issues (Out of Scope):**
   - *Towns and Towers `1.12`*: Legacy Allay listener payloads remain an upstream issue in Towns and Towers. A separate private local repair utility is not bundled in the mod JAR.
   - *The Man from the Fog*: Upstream invalid animation filename warnings are not patched by Still Watching Core.
   - *TZP*: Missing upstream sound asset warnings are not patched by Still Watching Core.
   - *The One Who Watches*: `toww_stalking` removal warnings originate upstream; Core does not install entity-removal or spawn-cancellation hooks to suppress them.

3. **Removed Disputed Compatibility Packs:**
   The 17 disputed C4 (`c4_valhelsia`) and C5 (`c5_anomaly`) compatibility resources omitted in V1.0.1 remain omitted pending rights-holder authorization.

4. **Downgrade to 1.0.x:**
   Returning a `1.1.x` world to `1.0.0` or `1.0.1` requires restoring a pre-upgrade world backup to avoid losing awareness of the 128 additional quests.
