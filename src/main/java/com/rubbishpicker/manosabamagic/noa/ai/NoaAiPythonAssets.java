package com.rubbishpicker.manosabamagic.noa.ai;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

final class NoaAiPythonAssets {
    private NoaAiPythonAssets() {
    }

    private static final String RESOURCE_SCRIPT = "assets/manosabamagic/python/noa_image_service.py";

    static Path getWorkDir() {
        return FMLPaths.CONFIGDIR.get().resolve(ManosabaMagic.MODID).resolve("noa_python");
    }

    static Path ensureScriptExtracted() throws IOException {
        Path dir = getWorkDir();
        Files.createDirectories(dir);

        Path scriptPath = dir.resolve("noa_image_service.py");
        try (InputStream in = NoaAiPythonAssets.class.getClassLoader().getResourceAsStream(RESOURCE_SCRIPT)) {
            if (in == null) {
                throw new IOException("Missing resource: " + RESOURCE_SCRIPT);
            }
            Files.copy(in, scriptPath, StandardCopyOption.REPLACE_EXISTING);
        }
        return scriptPath;
    }
}
