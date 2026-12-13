/* SPDX-License-Identifier: Apache-2.0
 * Copyright 2026 SoumyajitXD
 */
package com.soumyajitxd.stillwatchingcore;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Source-level guard; this does not substitute for starting a dedicated server. */
class DedicatedServerBoundaryTest {
    @Test
    void commonSourcesDoNotReferenceClientClassesOutsideGuardedBootstrap() throws IOException {
        Path root = Path.of("src/main/java/com/soumyajitxd/stillwatchingcore");
        Path entry = root.resolve("StillWatchingCore.java");
        String bootstrap = Files.readString(entry);
        String guardedCall = "com.soumyajitxd.stillwatchingcore.client.ClientBootstrap.init();";
        assertTrue(bootstrap.contains("DistExecutor.safeRunWhenOn(Dist.CLIENT, () -> ClientBootstrapProxy::registerClient)"));
        assertTrue(bootstrap.contains(guardedCall));
        List<String> forbidden = List.of("net.minecraft.client.", "net.minecraftforge.client.",
                "com.mojang.blaze3d.", "org.lwjgl.", "com.soumyajitxd.stillwatchingcore.client.");
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path path : paths.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> !p.startsWith(root.resolve("client"))).toList()) {
                String source = Files.readString(path);
                if (path.equals(entry)) source = source.replace(guardedCall, "");
                for (String reference : forbidden) {
                    assertFalse(source.contains(reference), () -> path + " references " + reference);
                }
            }
        }
    }
}
