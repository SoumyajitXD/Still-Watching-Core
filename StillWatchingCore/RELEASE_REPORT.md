# Release Engineering Report — Still Watching Core V1.1.0

**Verdict:** **FINALIZED, QUALIFIED AND READY FOR PUBLICATION**

## 1. Executive Summary

Operation Iron Crown has finalized **Still Watching Core `1.1.0`** from the manually approved **`V1.0.2-dev.7`** behavioral baseline. The developer intentionally promoted the release version from `1.0.2` to `1.1.0` to reflect the doubled quest catalogue (128 to 256 quests across 8 chapters) and accumulated stability, compatibility, and UI improvements.

Minecraft was **never launched** during this release engineering operation, and **no remote publication** (GitHub push, release, or CurseForge upload) was performed.

## 2. Final Artifact Metadata

- **Public JAR:** `releases/V1.1.0/stillwatchingcore-1.1.0.jar`
- **Gradle output JAR:** `build/libs/StillWatchingCore-1.1.0.jar` (identical bytes)
- **Size:** `1,004,368` bytes
- **SHA-256:** `20096ad0ab40818bca9c0b84a93fb726d5a0f9f34d7aeb80dbfe7c98b22a4778`
- **Mod ID:** `stillwatchingcore`
- **Product Version:** `1.1.0`
- **Minecraft / Forge / Java:** `1.20.1` / `47.4.29` (`[47,)`) / Java `17` (class major `61`)
- **License:** `Apache-2.0` (original code and procedural artwork; see `LICENSE`, `NOTICE`, `THIRD-PARTY-NOTICES.md`, `ASSET-PROVENANCE.md`)

## 3. Baseline & Equivalence Traceability

- **Preserved Dev.7 Baseline:** `development/V1.0.2-dev.7/StillWatchingCore-1.0.2-dev.7.jar` (`1,004,379` bytes, SHA-256 `a6c9c16fbec8e5633afb4d8000209303e887c46b4a07b0d1e61bd83931b9e33b`)
- **Equivalence Result:** **503 / 505 entries byte-for-byte identical.** Only `META-INF/MANIFEST.MF` and `META-INF/mods.toml` changed (`1.0.2-dev.7` -> `1.1.0`). Zero unexpected runtime or resource differences.
- **Note on Gameplay Approval:** The developer manually gameplay-tested `V1.0.2-dev.7`. `V1.1.0` inherits that approval through demonstrated entry-level equivalence; `V1.1.0` itself was not manually launched in Minecraft.

## 4. Build, Test & Reproducibility

- Two independent clean builds (`clean check --no-daemon --no-configuration-cache --no-build-cache --rerun-tasks --max-workers=2`) under Eclipse Adoptium JDK `17.0.17+10` completed with exit code `0` (`52s` and `54s`).
- **Tests:** `122/122` passed across `41` JUnit 5 suites (`0` failed, `0` errors, `0` skipped).
- **Reproducibility:** Build 1 and Build 2 are **byte-for-byte identical** (`20096ad0ab40818bca9c0b84a93fb726d5a0f9f34d7aeb80dbfe7c98b22a4778`).
- **Campaign Lock:** `:verifyCampaignLock` PASSED (338 locked campaign files unchanged).
- **FTB Independence:** `:verifyNoFtbReferences` PASSED (0 references).
- **Packaging & Licensing:** `:verifyPackagingAndLicensing` PASSED (8 chapters, 256 quests, Java 17 max class major `61`, zero duplicate/test/C4/C5 entries).

## 5. Quest Catalogue Summary

- **8 chapters**, **256 quests** (32 per chapter)
- **128/128** V1.0.1 quests preserved, **0** removed, **128** added
- **0** duplicates, **0** unresolved references, **0** cycles, **0** unreachable quests, **0** malformed objectives/rewards, **0** missing localization keys

## 6. Licensing & Third-Party Provenance

- Original code and procedural artwork are Apache-2.0 licensed (`LICENSE`, `NOTICE`, `ASSET-PROVENANCE.md`).
- Disputed C4/C5 compatibility packs omitted in V1.0.1 remain omitted in V1.1.0.
- Third-party tools and runtime references retain their respective terms (`THIRD-PARTY-NOTICES.md`).
- `still-watching-core-logo.png` is included per creator request as documented in `ASSET-PROVENANCE.md`.

## 7. Known Limitations

See [KNOWN_ISSUES.md](KNOWN_ISSUES.md). No release-blocking defects remain.
