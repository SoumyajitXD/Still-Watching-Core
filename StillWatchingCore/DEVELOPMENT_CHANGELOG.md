# Still Watching Core 1.1.1 (Operation Nightfall) — release changelog

Final stable release for Minecraft `1.20.1` | Forge `47.4.32` | Java `17` | Apache-2.0.
CurseForge Release Type: **Release** (not Beta).

Validation Note: Manual runtime testing passed cleanly on `1.1.1-rc.1`. `1.1.1` is a zero-functional-diff version promotion built and offline-verified cleanly.

## V1.1.1 finalization (from V1.1.1-rc.1)

- Promote version metadata from `1.1.1-rc.1` to `1.1.1` with zero functional runtime code changes.
- Retain all V1.1.1-rc.1 changes and documentation below.

## Historical V1.1.1-rc.1 changes

- Replace `still-watching-core-logo.png` with a lossless 1024×1024 RGBA PNG converted from the official brand icon `01-project-icon.jpg` (`SHA-256: 0ce08bcbaf83ba5c43a26f18a99dca8486324a292ac31c1a7f8575a1e9147e6c`).
- Set `logoBlur=false` in `META-INF/mods.toml` for crisp display in Forge `ModListScreen`.
- Add PNG magic-header regression check in `ReleaseRegressionGatesTest` for `still-watching-core-logo.png`.
- Promote version metadata from `1.1.1-dev.1` to `1.1.1-rc.1` and update `ASSET-PROVENANCE.md`.

## Log-driven audits (from V1.1.1-dev.1 manual test)

- `the_one_who_watches:toww_stalking` "marked as removed already": verified in code that Core contains zero entity `.discard()` calls, zero entity `.remove(...)` calls, and zero `EntityJoinLevelEvent` / spawn-cancellation hooks. This warning originates upstream in `TheOneWhoWatches`; no Core workaround added.
- `packHostGuardrailAdvisoryEnabled` config correction warning: verified all 16 `COMMON_SPEC` keys and 18 `CLIENT_SPEC` keys in `StillWatchingConfig` are registered cleanly and read in `onLoad(ModConfigEvent)`. The one-time `null -> true` correction occurs when loading a pre-V1.1.1 `stillwatchingcore-common.toml` missing the new key. Second-boot cleanliness requires manual confirmation.
- Stability & side-safety sweep: verified all `net.minecraft.client.*` imports stay strictly inside `com.soumyajitxd.stillwatchingcore.client.*` behind `DistExecutor.safeRunWhenOn(Dist.CLIENT, ...)`, caches/maps clear on logout and server stop, and rendering optimization remains strictly deferred to Compilium.

## Baseline from 1.1.1-dev.1

- Reuse primitive inventory item totals for stateful inventory objectives, eliminating boxed totals and entry nodes on the relevant path.
- Reuse immutable NBT schema-validation key sets across player/quest records.
- Cache completion totals, chapter completion counts and unclaimed reward availability per client progress revision, reducing repeated campaign scans.
- Cache chapter and selected quest text measurements/labels, refreshing on definitions, resource reload, language, width and screen initialization. Refresh active search on registry replacement.

## Compatibility and reliability

- Update the development Forge dependency from 47.4.29 to 47.4.32 with the existing loader metadata range.
- Extend the narrow Midnight Lurker 3.3.7 isolation guard to the inspected 47.4.32 ownership path. Verify the armor-cache setter's bytecode and actual installed handler before enabling the detached stack copy. Fail closed and give a concise diagnostic in unknown/malformed environments.
- Add focused offline regression coverage for inventory aggregation, schema retention, client progress/reward invalidation and equipment compatibility fixtures.

The campaign's 256 quests, eight chapters, objectives, prerequisites, rewards, configuration defaults and persistent/wire formats are preserved. Existing rendering-ownership policy, world-generation advisory boundary and logging behavior are preserved. Actual startup, graphics, progression and equipment behavior require manual validation.
