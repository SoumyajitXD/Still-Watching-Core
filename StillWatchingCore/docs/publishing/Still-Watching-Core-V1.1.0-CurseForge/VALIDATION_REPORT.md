# Publishing validation — V1.1.0

## Passed

- Local final JAR and commit-pinned public release match byte-for-byte; CRC and counts passed. Previous JAR compared directly. Source and release evidence are listed in `FEATURE_VERIFICATION.md`.
- Nine of nine JPEG files returned HTTP 200, parsed successfully, and matched the official local originals byte-for-byte. Seven used once each; no broken raw image sources. Public artifact pin `d127b06e283b642b5b45f9c4cc05d7c01d0874c8`.
- Strict HTML5 fragment parser accepted the markup. Every tag and attribute was checked against a minimal allowlist from the official CurseForge article. Inline CSS limited to font-size, line-height, text-align and width. Maximum explicit heading size 30 px. No script, iframe, unsupported CSS or placeholders.
- Editorial artwork disclosure present. No sponsor banner or third-party download link. Project-specific license and notices linked; install instructions point to CurseForge files.
- Release statistics and version agree with JAR; V1.0.1 historical references explain the expansion or upgrading.

## Link checks

| Link | HTTP result |
|---|---|
| [Project files](https://www.curseforge.com/minecraft/mc-mods/still-watching-core/files/all?page=1&pageSize=20&showAlphaFiles=hide) | 403 |
| [Still Watching modpack](https://www.curseforge.com/minecraft/modpacks/still-watching) | 403 |
| [GitHub repository](https://github.com/SoumyajitXD/Still-Watching-Core) | 200 |
| [Issue tracker](https://github.com/SoumyajitXD/Still-Watching-Core/issues) | 200 |
| [Full changelog](https://github.com/SoumyajitXD/Still-Watching-Core/blob/main/StillWatchingCore/CHANGELOG.md) | 200 |
| [Apache-2.0 license](https://github.com/SoumyajitXD/Still-Watching-Core/blob/main/LICENSE) | 200 |
| [Third-party notices](https://github.com/SoumyajitXD/Still-Watching-Core/blob/main/StillWatchingCore/THIRD-PARTY-NOTICES.md) | 200 |

CurseForge returned 403 to the Python HTTP client, but both exact destination pages were independently retrieved in the web browsing tool. The public files tab was reached through the live Core page and explicitly lists V1.1.0 as a release dated Dec 20, 2026. The public modpack description was also retrieved. All seven link destinations therefore have positive response or browser evidence. The existing Core description still shows the older content, including images hosted at `raw.githubusercontent.com`.

## Official policy and limits

- [Supported HTML and CSS](https://support.curseforge.com/support/solutions/articles/9000284625-supported-html-tags-css-for-project-descriptions) (15 Sep 2026). Images allow `src`, `alt`, `width`, `height`; width and the other actual inline styles are documented. The domain list is specifically for iframe/embed and link-out behavior. It is not a separate image-host allowlist. Existing public Core raw GitHub image tags provide concrete project-level evidence.
- [Moderation policies](https://support.curseforge.com/support/solutions/articles/9000197279-moderation-policies) (22 Oct 2026). Clear functional description, disclosure for potentially misleading AI-assisted artwork, placement restrictions for affiliate content, no external file-download promotion.
- [Project submission guide](https://support.curseforge.com/support/solutions/articles/9000199552-project-submission-guide-and-tips). Single-sentence summary and useful description provided.
- The HTML fragment has no dependencies on preview CSS. The preview uses local CSS to approximate a dark site theme. Site fonts, widths and sanitizer behavior can differ.
- Actual author/editor sanitation and moderation approval remain unverified. No live edit was authorized.

## Chrome preview checks

The standalone preview was rendered in installed Chrome headless at 1440 × 900, 390 × 844, and 320 × 740. At each viewport all seven JPEGs loaded with correct natural dimensions and preserved proportions. Document widths were 1425 (desktop scrollbar), 390 and 320 px respectively; no horizontal overflow. Computed headings were 30 and 24 px. Desktop and 390 px opening screenshots were visually inspected; chapter names are independently supplied as readable HTML text. The preview is an approximation of CurseForge, and does not test actual editor sanitation.

## Repository destination

Existing root `curseforge-description.html` is the canonical fragment. The complete documentation package is stored under `StillWatchingCore/docs/publishing/Still-Watching-Core-V1.1.0-CurseForge/` on the repository; publication is verified separately against the remote commit.
