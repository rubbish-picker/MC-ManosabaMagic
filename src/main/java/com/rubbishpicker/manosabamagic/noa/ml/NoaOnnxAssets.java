package com.rubbishpicker.manosabamagic.noa.ml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.neoforged.fml.loading.FMLPaths;

final class NoaOnnxAssets {
    private NoaOnnxAssets() {
    }

    private static final String RESOURCE_DIR = "assets/manosabamagic/onnx/";
    private static final String MODEL = RESOURCE_DIR + "custom_model.onnx";
    private static final String MODEL_DATA = RESOURCE_DIR + "custom_model.onnx.data";

    static Path getWorkDir() {
        return FMLPaths.CONFIGDIR.get().resolve(ManosabaMagic.MODID).resolve("noa_onnx");
    }

    static ExtractedAssets ensureExtracted() throws IOException {
        Path dir = getWorkDir();
        Files.createDirectories(dir);

        Path model = copyIfMissing(MODEL, dir.resolve("custom_model.onnx"));
        Path modelData = copyIfMissing(MODEL_DATA, dir.resolve("custom_model.onnx.data"));
        return new ExtractedAssets(model, modelData);
    }

    private static Path copyIfMissing(String resourceName, Path dest) throws IOException {
        if (Files.exists(dest)) {
            return dest;
        }

        try (InputStream in = NoaOnnxAssets.class.getClassLoader().getResourceAsStream(resourceName)) {
            if (in == null) {
                throw new IOException("Missing resource: " + resourceName);
            }
            Files.copy(in, dest);
            return dest;
        }
    }

    record ExtractedAssets(Path model, Path modelData) {
    }
}
