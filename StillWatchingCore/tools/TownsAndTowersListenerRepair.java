// SPDX-License-Identifier: Apache-2.0
// A private, offline transformation of the verified Towns and Towers 1.12 template.
// The generated datapack contains the user's locally supplied CC-BY-NC-SA asset.
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public final class TownsAndTowersListenerRepair {
    private static final String JAR_SHA =
            "9c8115af7109579da990249fdd67b38323a45be70f8a3a962b61da69c7021984";
    private static final String TEMPLATE_SHA =
            "d0d1fb1e575734c3adab9e4e2abce922ec487678e59b03c90521a8fd2e669e78";
    private static final String TEMPLATE =
            "data/kaisyn/structures/outpost/towers/snowy_plains/base_plate.nbt";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: <original JAR> <new scratch datapack ZIP>");
        Path source = Path.of(args[0]);
        Path target = Path.of(args[1]);
        if (!sha(Files.readAllBytes(source)).equals(JAR_SHA)) {
            throw new IOException("Unsupported input JAR SHA-256");
        }

        byte[] original;
        byte[] license;
        try (ZipFile zip = new ZipFile(source.toFile())) {
            original = zip.getInputStream(zip.getEntry(TEMPLATE)).readAllBytes();
            license = zip.getInputStream(zip.getEntry("LICENSE")).readAllBytes();
        }
        if (!sha(original).equals(TEMPLATE_SHA)) throw new IOException("Unexpected template content");
        CompoundTag before = read(original);
        CompoundTag after = before.copy();
        int changes = repair(after);
        if (changes != 2) throw new IOException("Expected two affected allays, found " + changes);
        if (repair(after) != 0) throw new IOException("Transformation is not idempotent");

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        NbtIo.writeCompressed(after, bytes);
        byte[] patched = bytes.toByteArray();
        CompoundTag roundtrip = read(patched);
        if (!roundtrip.equals(after)) throw new IOException("Roundtrip mismatch");
        for (Tag entity : roundtrip.getList("entities", Tag.TAG_COMPOUND)) {
            CompoundTag nbt = ((CompoundTag) entity).getCompound("nbt");
            if (nbt.getString("id").equals("minecraft:allay")) {
                CompoundTag selector = nbt.getCompound("listener").getCompound("selector");
                if (!selector.contains("tick", Tag.TAG_LONG) || selector.getLong("tick") != -1L
                        || selector.contains("event") || selector.size() != 1) {
                    throw new IOException("Unexpected empty selector");
                }
                nbt.getCompound("listener").remove("selector");
            }
        }
        if (!before.equals(roundtrip)) throw new IOException("Unrelated NBT changed");
        try (ZipOutputStream output = new ZipOutputStream(
                Files.newOutputStream(target, StandardOpenOption.CREATE_NEW))) {
            entry(output, TEMPLATE, patched);
            entry(output, "pack.mcmeta", """
                    {"pack":{"pack_format":15,"description":"Local Towns and Towers 1.12 allay listener repair"}}
                    """.getBytes(StandardCharsets.UTF_8));
            entry(output, "LICENSE", license);
            entry(output, "ATTRIBUTION.txt", """
                    Towns and Towers 1.12, original template by the Towns and Towers project.
                    https://modrinth.com/datapack/towns-and-towers/version/1.12
                    Original and adapted template licensed CC BY-NC-SA 4.0.
                    Change: add empty selector to two legacy allay listener compounds.
                    """.getBytes(StandardCharsets.UTF_8));
        }
        System.out.printf("DataVersion=%d, repaired=%d, original=%s, patched=%s, archive=%s%n",
                before.getInt("DataVersion"), changes, sha(original), sha(patched), sha(Files.readAllBytes(target)));
        System.out.println("Verified structural equality after removing ONLY the added selector compounds.");
    }

    static int repair(CompoundTag template) throws IOException {
        ListTag entities = template.getList("entities", Tag.TAG_COMPOUND);
        int changes = 0;
        for (Tag entry : entities) {
            CompoundTag entity = ((CompoundTag) entry).getCompound("nbt");
            if (!entity.getString("id").equals("minecraft:allay")) continue;
            CompoundTag listener = entity.getCompound("listener");
            if (listener.contains("selector")) continue;
            if (!listener.contains("event_delay", Tag.TAG_INT) || listener.getInt("event_delay") != 0
                    || listener.contains("event") || listener.getInt("range") != 16
                    || !listener.contains("event_distance", Tag.TAG_FLOAT)
                    || listener.getFloat("event_distance") != 0.0f
                    || !listener.getCompound("source").getString("type").equals("minecraft:entity")) {
                throw new IOException("Unexpected legacy listener schema");
            }
            CompoundTag selector = new CompoundTag();
            selector.putLong("tick", -1L);
            listener.put("selector", selector);
            changes++;
        }
        return changes;
    }

    private static CompoundTag read(byte[] bytes) throws IOException {
        return NbtIo.readCompressed(new ByteArrayInputStream(bytes));
    }

    private static String sha(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static void entry(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(0);
        zip.putNextEntry(entry);
        zip.write(bytes);
        zip.closeEntry();
    }
}
