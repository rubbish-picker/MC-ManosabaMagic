package com.rubbishpicker.manosabamagic.anan.spell;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.Locale;

/**
 * Manages a long-lived python sidecar process for Anan spell resolution.
 */
final class AnanPythonSidecarManager {
    private static final int STDERR_LOG_MAX_CHARS = 160;

    private AnanPythonSidecarManager() {
    }

    private static final Gson GSON = new Gson();

    private static final ExecutorService READ_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "manosabamagic-anan-python-read");
        t.setDaemon(true);
        return t;
    });
    private static final Object REQUEST_LOCK = new Object();

    private static Process process;
    private static BufferedWriter processStdin;
    private static BufferedReader processStdout;
    private static Thread stderrThread;
    private static volatile Thread warmupThread;
    private static volatile boolean stopping;

    static synchronized void startIfEnabled() {
        if (!Config.ANAN_SERVER.pythonResolverEnabled.get()) {
            return;
        }
        if (isAlive()) {
            return;
        }

        try {
            Path scriptPath = AnanPythonAssets.ensureScriptExtracted();
            ProcessBuilder pb = new ProcessBuilder(
                    Config.ANAN_SERVER.pythonExecutable.get(),
                    "-u",
                    scriptPath.toString(),
                    "--server");
            // Keep JSON/stdin behavior consistent across direct python.exe and wrapper.bat
            // launches.
            pb.environment().put("PYTHONUTF8", "1");
            pb.environment().put("PYTHONIOENCODING", "UTF-8");
            Process newProcess = pb.start();

            stopping = false;
            process = newProcess;
            processStdin = new BufferedWriter(
                    new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
            processStdout = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            stderrThread = createStderrThread(newProcess.getErrorStream());
            stderrThread.start();

            ManosabaMagic.LOGGER.info("Anan python sidecar started: exe='{}'",
                    Config.ANAN_SERVER.pythonExecutable.get());
            warmupLocalEmbeddingAsyncIfNeeded();
        } catch (IOException ex) {
            ManosabaMagic.LOGGER.warn("Failed to start Anan python sidecar: exe='{}'",
                    Config.ANAN_SERVER.pythonExecutable.get(), ex);
            cleanupHandles();
        }
    }

    static synchronized void stop() {
        stopping = true;

        Thread runningWarmup = warmupThread;
        warmupThread = null;
        if (runningWarmup != null) {
            runningWarmup.interrupt();
        }

        Process runningProcess = process;
        BufferedWriter stdin = processStdin;
        BufferedReader stdout = processStdout;
        cleanupHandles();

        closeQuietly(stdin);
        closeQuietly(stdout);

        if (runningProcess != null) {
            runningProcess.destroy();
            if (runningProcess.isAlive()) {
                runningProcess.destroyForcibly();
            }
        }
        ManosabaMagic.LOGGER.info("Anan python sidecar stopped");
    }

    static Optional<String> request(String requestJson, int timeoutMs) {
        return requestInternal(requestJson, timeoutMs, true);
    }

    static boolean clearCache(int timeoutMs) {
        JsonObject payload = new JsonObject();
        payload.addProperty("clear_cache", true);
        payload.addProperty("text", "__clear_cache__");
        payload.add("available_functions", new JsonArray());

        Optional<String> responseOpt = requestInternal(GSON.toJson(payload), timeoutMs, false);
        if (responseOpt.isEmpty()) {
            ManosabaMagic.LOGGER.warn("Anan python cache clear failed: no response");
            return false;
        }
        try {
            JsonObject response = GSON.fromJson(responseOpt.get(), JsonObject.class);
            boolean ok = response != null && response.has("ok") && response.get("ok").getAsBoolean();
            String message = response != null && response.has("message")
                    ? response.get("message").getAsString()
                    : "no message";
            if (ok) {
                ManosabaMagic.LOGGER.info("Anan python cache cleared: {}", message);
            } else {
                ManosabaMagic.LOGGER.warn("Anan python cache clear rejected: {}", message);
            }
            return ok;
        } catch (Exception ex) {
            ManosabaMagic.LOGGER.warn("Anan python cache clear parse failed: {}", responseOpt.get(), ex);
            return false;
        }
    }

    private static Optional<String> requestInternal(String requestJson, int timeoutMs, boolean stopOnFailure) {
        if (requestJson == null || requestJson.isBlank()) {
            return Optional.empty();
        }

        Process currentProcess;
        BufferedWriter stdin;
        BufferedReader stdout;
        synchronized (AnanPythonSidecarManager.class) {
            if (!isAlive()) {
                startIfEnabled();
            }
            if (!isAlive()) {
                ManosabaMagic.LOGGER.warn("Anan python sidecar unavailable: process not alive after start attempt");
                return Optional.empty();
            }
            currentProcess = process;
            stdin = processStdin;
            stdout = processStdout;
        }

        try {
            synchronized (REQUEST_LOCK) {
                stdin.write(requestJson);
                stdin.newLine();
                stdin.flush();

                Future<String> outFuture = READ_EXECUTOR.submit(stdout::readLine);
                String line = outFuture.get(Math.max(100, timeoutMs), TimeUnit.MILLISECONDS);
                if (line == null || line.isBlank()) {
                    if (!stopping) {
                        ManosabaMagic.LOGGER.warn("Anan python sidecar returned blank line");
                    }
                    if (stopOnFailure) {
                        stop();
                    }
                    return Optional.empty();
                }
                return Optional.of(line);
            }
        } catch (TimeoutException ex) {
            ManosabaMagic.LOGGER.warn("Anan python sidecar request timed out after {} ms", timeoutMs);
            if (stopOnFailure) {
                stop();
            }
            return Optional.empty();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            if (!stopping) {
                ManosabaMagic.LOGGER.debug("Anan python sidecar request interrupted", ex);
            }
            if (stopOnFailure) {
                stop();
            }
            return Optional.empty();
        } catch (ExecutionException | IOException ex) {
            if (!stopping || currentProcess == null || currentProcess.isAlive()) {
                ManosabaMagic.LOGGER.warn("Anan python sidecar request failed", ex);
            }
            if (stopOnFailure) {
                stop();
            }
            return Optional.empty();
        }
    }

    private static boolean isAlive() {
        return process != null && process.isAlive() && processStdin != null && processStdout != null;
    }

    private static Thread createStderrThread(InputStream stderr) {
        Thread t = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stderr, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.isBlank() && !shouldSuppressStderrLine(line)) {
                        ManosabaMagic.LOGGER.debug("Anan python stderr: {}", abbreviateLogLine(line));
                    }
                }
            } catch (IOException ex) {
                ManosabaMagic.LOGGER.debug("Anan python stderr reader ended", ex);
            }
        }, "manosabamagic-anan-python-stderr");
        t.setDaemon(true);
        return t;
    }

    private static void cleanupHandles() {
        process = null;
        processStdin = null;
        processStdout = null;
        stderrThread = null;
    }

    private static void closeQuietly(Closeable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (IOException ignored) {
        }
    }

    private static void warmupLocalEmbeddingAsyncIfNeeded() {
        String provider = Config.ANAN_SERVER.pythonEmbeddingProvider.get();
        String normalizedProvider = provider == null ? "" : provider.trim().toLowerCase();
        if ("remote".equals(normalizedProvider)) {
            return;
        }

        Thread existing = warmupThread;
        if (existing != null && existing.isAlive()) {
            return;
        }

        Thread warmupThread = new Thread(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("warmup_local_embedding", true);
                payload.addProperty("text", "__warmup__");
                payload.add("available_functions", new JsonArray());
                payload.addProperty("local_embedding_model", Config.ANAN_SERVER.pythonLocalEmbeddingModel.get());
                payload.addProperty("local_embedding_device", Config.ANAN_SERVER.pythonLocalEmbeddingDevice.get());

                int timeoutMs = Math.max(180_000, Config.ANAN_SERVER.pythonResolverTimeoutMs.get() * 10);
                Optional<String> response = requestInternal(GSON.toJson(payload), timeoutMs, false);
                if (Thread.currentThread().isInterrupted() || stopping) {
                    return;
                }
                if (response.isPresent()) {
                    ManosabaMagic.LOGGER.info(
                            "Anan local embedding warmup completed: model='{}' device='{}'",
                            Config.ANAN_SERVER.pythonLocalEmbeddingModel.get(),
                            Config.ANAN_SERVER.pythonLocalEmbeddingDevice.get());
                } else {
                    ManosabaMagic.LOGGER.warn(
                            "Anan local embedding warmup failed: model='{}' device='{}'",
                            Config.ANAN_SERVER.pythonLocalEmbeddingModel.get(),
                            Config.ANAN_SERVER.pythonLocalEmbeddingDevice.get());
                }
            } finally {
                if (AnanPythonSidecarManager.warmupThread == Thread.currentThread()) {
                    AnanPythonSidecarManager.warmupThread = null;
                }
            }
        }, "manosabamagic-anan-python-warmup");
        warmupThread.setDaemon(true);
        AnanPythonSidecarManager.warmupThread = warmupThread;
        warmupThread.start();
    }

    private static boolean shouldSuppressStderrLine(String line) {
        String normalized = line.trim().toLowerCase(Locale.ROOT);
        return normalized.isBlank()
                || normalized.contains("loading weights:")
                || normalized.contains("loading checkpoint shards")
                || normalized.contains("fetching ")
                || normalized.contains("download")
                || normalized.contains("it/s")
                || normalized.contains("s/it")
                || normalized.contains("████")
                || normalized.matches(".*\\d+%.*");
    }

    private static String abbreviateLogLine(String line) {
        String normalized = line.replace('\r', ' ').replace('\n', ' ').trim();
        if (normalized.length() <= STDERR_LOG_MAX_CHARS) {
            return normalized;
        }
        return normalized.substring(0, STDERR_LOG_MAX_CHARS - 3) + "...";
    }
}
