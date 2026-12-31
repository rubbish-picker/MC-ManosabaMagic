package com.rubbishpicker.manosabamagic.noa.ml;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.imageio.ImageIO;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

public final class NoaOnnxImageClassifier {
    private NoaOnnxImageClassifier() {
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "manosabamagic-noa-onnx");
        t.setDaemon(true);
        return t;
    });

    private static final Map<String, Boolean> HASH_CACHE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, CompletableFuture<Boolean>> IN_FLIGHT = new ConcurrentHashMap<>();

    private static volatile OrtEnvironment ENV;
    private static volatile OrtSession SESSION;
    private static volatile String INPUT_NAME;

    private static final int INPUT_SIZE = 224;
    private static final int RESIZE_TO = (int) Math.round(INPUT_SIZE * 1.14); // 255

    private static final float[] MEAN = new float[] { 0.485f, 0.456f, 0.406f };
    private static final float[] STD = new float[] { 0.229f, 0.224f, 0.225f };

    public static void classifyAndCache(Player player, ResourceLocation motive, BufferedImage image) {
        if (motive == null || image == null) {
            return;
        }
        if (player != null && player.level() != null && player.level().isClientSide) {
            return;
        }
        if (!Config.NOA_SERVER.cocoPaintingClassifierEnabled.get()) {
            return;
        }

        // already known (true OR false)
        if (NoaCocoPaintingRegistry.isKnownMotive(motive)) {
            return;
        }

        IN_FLIGHT.computeIfAbsent(motive, k -> CompletableFuture.supplyAsync(() -> {
            try {
                boolean isTarget = classifyImage(image);
                NoaCocoPaintingRegistry.setMotiveIsTarget(motive, isTarget);
                if (isTarget) {
                    ManosabaMagic.LOGGER.debug("NOA ONNX classifier: motive {} is TARGET", motive);
                } else {
                    ManosabaMagic.LOGGER.debug("NOA ONNX classifier: motive {} is Negative", motive);
                }
                return isTarget;
            } catch (Throwable t) {
                ManosabaMagic.LOGGER.warn("NOA ONNX classifier failed for motive {}", motive, t);
                if (isMissingOnnxRuntime(t)) {
                    // Keep as unknown so it can be retried after fixing the runtime classpath.
                    return false;
                }

                // Treat other failures as not-target to avoid repeatedly re-processing the same
                // bad image.
                NoaCocoPaintingRegistry.setMotiveIsTarget(motive, false);
                return false;
            } finally {
                IN_FLIGHT.remove(motive);
            }
        }, EXECUTOR));
    }

    private static boolean isMissingOnnxRuntime(Throwable t) {
        for (Throwable cur = t; cur != null; cur = cur.getCause()) {
            if (cur instanceof NoClassDefFoundError || cur instanceof ClassNotFoundException) {
                return true;
            }
        }
        return false;
    }

    private static boolean classifyImage(BufferedImage image) throws Exception {
        String hash = sha256OfPng(image);
        Boolean cached = HASH_CACHE.get(hash);
        if (cached != null) {
            return cached.booleanValue();
        }

        boolean result = runOnnxOnce(image);
        HASH_CACHE.put(hash, result);
        return result;
    }

    private static boolean runOnnxOnce(BufferedImage image) throws Exception {
        ensureSession();
        OrtSession session = SESSION;
        OrtEnvironment env = ENV;
        if (session == null || env == null || INPUT_NAME == null) {
            return false;
        }

        float[] chw = preprocessToNchw(image);
        long[] shape = new long[] { 1, 3, INPUT_SIZE, INPUT_SIZE };

        try (OnnxTensor input = OnnxTensor.createTensor(env, FloatBuffer.wrap(chw), shape);
                OrtSession.Result out = session.run(Map.of(INPUT_NAME, input))) {

            Object v = out.get(0).getValue();
            float[] logits;
            if (v instanceof float[][] arr2 && arr2.length > 0) {
                logits = arr2[0];
            } else if (v instanceof float[] arr1) {
                logits = arr1;
            } else {
                return false;
            }

            float[] probs = softmax(logits);
            int targetIndex = 1;
            int pred = argmax(probs);
            float targetProb = (targetIndex >= 0 && targetIndex < probs.length) ? probs[targetIndex] : 0f;

            double threshold = Config.NOA_SERVER.cocoTargetThreshold.get();
            return pred == targetIndex && targetProb >= (float) threshold;
        }
    }

    private static synchronized void ensureSession() {
        if (SESSION != null && ENV != null && INPUT_NAME != null) {
            return;
        }

        try {
            NoaOnnxAssets.ExtractedAssets assets = NoaOnnxAssets.ensureExtracted();
            Path modelPath = assets.model();

            ENV = OrtEnvironment.getEnvironment();
            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            SESSION = ENV.createSession(modelPath.toAbsolutePath().toString(), opts);

            // assume single input
            INPUT_NAME = SESSION.getInputNames().iterator().next();
            ManosabaMagic.LOGGER.debug("NOA ONNX model loaded: {} (input={})", modelPath.getFileName(), INPUT_NAME);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.error("Failed initializing NOA ONNX runtime", t);
            SESSION = null;
            ENV = null;
            INPUT_NAME = null;
        }
    }

    private static float[] preprocessToNchw(BufferedImage src) {
        BufferedImage rgb = toRgb(src);
        BufferedImage resized = resizeKeepAspect(rgb, RESIZE_TO);
        BufferedImage cropped = centerCrop(resized, INPUT_SIZE, INPUT_SIZE);

        float[] out = new float[3 * INPUT_SIZE * INPUT_SIZE];
        int idxR = 0;
        int idxG = INPUT_SIZE * INPUT_SIZE;
        int idxB = 2 * INPUT_SIZE * INPUT_SIZE;

        for (int y = 0; y < INPUT_SIZE; y++) {
            for (int x = 0; x < INPUT_SIZE; x++) {
                int p = cropped.getRGB(x, y);
                float r = ((p >> 16) & 0xFF) / 255.0f;
                float g = ((p >> 8) & 0xFF) / 255.0f;
                float b = (p & 0xFF) / 255.0f;

                out[idxR++] = (r - MEAN[0]) / STD[0];
                out[idxG++] = (g - MEAN[1]) / STD[1];
                out[idxB++] = (b - MEAN[2]) / STD[2];
            }
        }

        return out;
    }

    private static BufferedImage toRgb(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_RGB) {
            return src;
        }
        BufferedImage dst = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        try {
            g.drawImage(src, 0, 0, null);
        } finally {
            g.dispose();
        }
        return dst;
    }

    private static BufferedImage resizeKeepAspect(BufferedImage src, int shortEdge) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= 0 || h <= 0) {
            return src;
        }

        int newW;
        int newH;
        if (w < h) {
            newW = shortEdge;
            newH = (int) Math.round(h * (shortEdge / (double) w));
        } else {
            newH = shortEdge;
            newW = (int) Math.round(w * (shortEdge / (double) h));
        }

        BufferedImage dst = new BufferedImage(newW, newH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            g.drawImage(src, 0, 0, newW, newH, null);
        } finally {
            g.dispose();
        }
        return dst;
    }

    private static BufferedImage centerCrop(BufferedImage src, int cw, int ch) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w == cw && h == ch) {
            return src;
        }

        int x0 = Math.max(0, (w - cw) / 2);
        int y0 = Math.max(0, (h - ch) / 2);

        BufferedImage out = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.drawImage(src, 0, 0, cw, ch, x0, y0, x0 + cw, y0 + ch, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    private static float[] softmax(float[] logits) {
        if (logits == null || logits.length == 0) {
            return new float[0];
        }

        float max = logits[0];
        for (int i = 1; i < logits.length; i++) {
            if (logits[i] > max) {
                max = logits[i];
            }
        }

        double sum = 0.0;
        double[] exps = new double[logits.length];
        for (int i = 0; i < logits.length; i++) {
            double e = Math.exp((double) logits[i] - (double) max);
            exps[i] = e;
            sum += e;
        }

        float[] out = new float[logits.length];
        double inv = sum <= 0.0 ? 0.0 : (1.0 / sum);
        for (int i = 0; i < logits.length; i++) {
            out[i] = (float) (exps[i] * inv);
        }
        return out;
    }

    private static int argmax(float[] a) {
        if (a == null || a.length == 0) {
            return -1;
        }
        int best = 0;
        float bestV = a[0];
        for (int i = 1; i < a.length; i++) {
            if (a[i] > bestV) {
                bestV = a[i];
                best = i;
            }
        }
        return best;
    }

    private static String sha256OfPng(BufferedImage image) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(64 * 1024);
        if (!ImageIO.write(image, "png", baos)) {
            throw new IOException("ImageIO.write returned false");
        }

        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(baos.toByteArray());
        return HexFormat.of().formatHex(digest);
    }
}
