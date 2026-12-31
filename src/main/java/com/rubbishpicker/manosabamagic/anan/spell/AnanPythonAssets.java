package com.rubbishpicker.manosabamagic.anan.spell;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

final class AnanPythonAssets {
    private AnanPythonAssets() {
    }

    private static final String RESOURCE_SCRIPT = "assets/manosabamagic/python/anan_spell_service.py";

    static Path getWorkDir() {
        return FMLPaths.CONFIGDIR.get().resolve(ManosabaMagic.MODID).resolve("anan_python");
    }

    static Path ensureScriptExtracted() throws IOException {
        Path dir = getWorkDir();
        Files.createDirectories(dir);

        Path scriptPath = dir.resolve("anan_spell_service.py");
        try (InputStream in = AnanPythonAssets.class.getClassLoader().getResourceAsStream(RESOURCE_SCRIPT)) {
            if (in == null) {
                throw new IOException("Missing resource: " + RESOURCE_SCRIPT);
            }
            Files.copy(in, scriptPath, StandardCopyOption.REPLACE_EXISTING);
        }
        return scriptPath;
    }
}
