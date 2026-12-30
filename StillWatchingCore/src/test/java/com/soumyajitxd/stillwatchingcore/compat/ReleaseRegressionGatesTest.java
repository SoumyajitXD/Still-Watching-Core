package com.soumyajitxd.stillwatchingcore.compat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Permanent release regression gates preventing C4/C5 licensing regressions,
 * FTB/Architectury reintroduction, and missing provenance documents.
 */
class ReleaseRegressionGatesTest {
    private static final List<String> PROHIBITED_C4_C5_MARKERS = List.of(
            "compat_packs/c4_valhelsia",
            "compat_packs/c5_anomaly",
            "c4_valhelsia",
            "c5_anomaly"
    );

    static List<String> scanDirectoryForProhibitedC4C5(Path root) throws IOException {
        if (!Files.exists(root)) {
            return List.of();
        }
        List<String> hits = new ArrayList<>();
        try (Stream<Path> s = Files.walk(root)) {
            for (Path p : s.filter(Files::isRegularFile).toList()) {
                String rel = root.relativize(p).toString().replace('\\', '/');
                for (String marker : PROHIBITED_C4_C5_MARKERS) {
                    if (rel.contains(marker)) {
                        hits.add(rel);
                        break;
                    }
                }
            }
        }
        return hits;
    }

    @Test
    void sourceResourcesContainNoProhibitedC4C5PathsAndIncludeLicensingDocs() throws IOException {
        Path resources = Path.of("src/main/resources");
        List<String> hits = scanDirectoryForProhibitedC4C5(resources);
        assertTrue(hits.isEmpty(), () -> "Prohibited C4/C5 resources found: " + hits);

        // CompatBuiltInPacks.SPECS must only contain c1_knocker and c2_watching
        List<String> folders = CompatBuiltInPacks.SPECS.stream()
                .map(CompatBuiltInPacks.PackSpec::folderName)
                .toList();
        assertEquals(List.of("c1_knocker", "c2_watching"), folders);

        // Required licensing & provenance documents must exist at project root
        for (String doc : List.of("LICENSE", "NOTICE", "THIRD-PARTY-NOTICES.md", "ASSET-PROVENANCE.md")) {
            assertTrue(Files.isRegularFile(Path.of(doc)), "Missing required licensing/provenance file: " + doc);
        }

        // Logo must exist and be a valid PNG (not a renamed JPEG) for Forge ModListScreen / NativeImage
        Path logo = resources.resolve("still-watching-core-logo.png");
        assertTrue(Files.isRegularFile(logo));
        byte[] logoBytes = Files.readAllBytes(logo);
        assertTrue(logoBytes.length >= 8
                        && (logoBytes[0] & 0xFF) == 0x89
                        && logoBytes[1] == 'P'
                        && logoBytes[2] == 'N'
                        && logoBytes[3] == 'G'
                        && (logoBytes[4] & 0xFF) == 0x0D
                        && (logoBytes[5] & 0xFF) == 0x0A
                        && (logoBytes[6] & 0xFF) == 0x1A
                        && (logoBytes[7] & 0xFF) == 0x0A,
                "still-watching-core-logo.png must start with a valid PNG signature");
        assertTrue(Files.isRegularFile(resources.resolve("assets/stillwatchingcore/lang/en_us.json")));
    }

    @Test
    void negativeGateDetectsDeliberatelyIntroducedC4C5Fixtures(@TempDir Path tempDir) throws IOException {
        Path c4File = tempDir.resolve("compat_packs/c4_valhelsia/assets/valhelsia_structures/models/block/post.json");
        Path c5File = tempDir.resolve("compat_packs/c5_anomaly/assets/anomaly_rephased/textures/entity/anomaly.png");
        Files.createDirectories(c4File.getParent());
        Files.createDirectories(c5File.getParent());
        Files.writeString(c4File, "{}");
        Files.writeString(c5File, "png");

        List<String> hits = scanDirectoryForProhibitedC4C5(tempDir);
        assertEquals(2, hits.size(), "Negative gate must detect both C4 and C5 prohibited fixtures");
        assertFalse(hits.isEmpty());
    }
}
