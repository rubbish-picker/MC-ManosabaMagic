package com.rubbishpicker.manosabamagic.noa.ai;

import com.google.gson.Gson;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class NoaAiPythonSidecarManager {
    private static final int STDERR_LOG_MAX_CHARS = 160;

    private NoaAiPythonSidecarManager() {
    }

    private static final Gson GSON = new Gson();
    private static final ExecutorService READ_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "manosabamagic-noa-python-read");
        t.setDaemon(true);
        return t;
    });

    private static Process process;
    private static BufferedWriter processStdin;
    private static BufferedReader processStdout;
    private static Thread stderrThread;

    static synchronized void startIfEnabled() {
        if (!Config.NOA_SERVER.noaAiEnabled.get()) {
            return;
        }
        if (isAlive()) {
            return;
        }

        String executable = Config.NOA_SERVER.noaAiPythonExecutable.get();
        if (executable == null || executable.isBlank()) {
            ManosabaMagic.LOGGER.warn("Noa AI python sidecar disabled: python executable is blank");
            return;
        }

        try {
            Path scriptPath = NoaAiPythonAssets.ensureScriptExtracted();
            ProcessBuilder pb = new ProcessBuilder(executable, "-u", scriptPath.toString(), "--server");
            pb.environment().put("PYTHONUTF8", "1");
            pb.environment().put("PYTHONIOENCODING", "UTF-8");
            Process newProcess = pb.start();

            process = newProcess;
            processStdin = new BufferedWriter(
                    new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
            processStdout = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            stderrThread = createStderrThread(newProcess.getErrorStream());
            stderrThread.start();
            ManosabaMagic.LOGGER.info("Noa AI python sidecar started: exe='{}'", executable);
        } catch (IOException ex) {
            ManosabaMagic.LOGGER.warn("Failed to start Noa AI python sidecar: exe='{}'", executable, ex);
            cleanupHandles();
        }
    }

    static synchronized void stop() {
        if (process != null) {
            process.destroy();
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }
        cleanupHandles();
        ManosabaMagic.LOGGER.info("Noa AI python sidecar stopped");
    }

    public static synchronized Optional<NoaImageResult> request(NoaImageRequest request, int timeoutMs) {
        if (request == null) {
            return Optional.empty();
        }
        if (!isAlive()) {
            startIfEnabled();
        }
        if (!isAlive()) {
            return Optional.empty();
        }

        String requestJson = GSON.toJson(request);
        try {
            processStdin.write(requestJson);
            processStdin.newLine();
            processStdin.flush();

            Future<String> outFuture = READ_EXECUTOR.submit(processStdout::readLine);
            String line = outFuture.get(Math.max(100, timeoutMs), TimeUnit.MILLISECONDS);
            if (line == null || line.isBlank()) {
                stop();
                return Optional.empty();
            }
            NoaImageResult parsed = GSON.fromJson(line, NoaImageResult.class);
            return Optional.ofNullable(parsed);
        } catch (TimeoutException ex) {
            ManosabaMagic.LOGGER.warn("Noa AI python request timed out after {} ms", timeoutMs);
            stop();
            return Optional.empty();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            ManosabaMagic.LOGGER.warn("Noa AI python request interrupted", ex);
            stop();
            return Optional.empty();
        } catch (ExecutionException | IOException ex) {
            ManosabaMagic.LOGGER.warn("Noa AI python request failed", ex);
            stop();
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
                        ManosabaMagic.LOGGER.debug("Noa AI python stderr: {}", abbreviateLogLine(line));
                    }
                }
            } catch (IOException ex) {
                ManosabaMagic.LOGGER.debug("Noa AI python stderr reader ended", ex);
            }
        }, "manosabamagic-noa-python-stderr");
        t.setDaemon(true);
        return t;
    }

    private static void cleanupHandles() {
        process = null;
        processStdin = null;
        processStdout = null;
        stderrThread = null;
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

    public static final class NoaImageRequest {
        public final String prompt;
        public final String api_key;
        public final String model;
        public final String base_url;
        public final String size;
        public final String response_format;
        public final List<String> reference_image_data_urls;
        public final int timeout_ms;

        public NoaImageRequest(String prompt, String apiKey, String model, String baseUrl, String size,
                String responseFormat, List<String> referenceImageDataUrls,
                int timeoutMs) {
            this.prompt = prompt;
            this.api_key = apiKey;
            this.model = model;
            this.base_url = baseUrl;
            this.size = size;
            this.response_format = responseFormat;
            this.reference_image_data_urls = referenceImageDataUrls;
            this.timeout_ms = timeoutMs;
        }
    }

    public static final class NoaImageResult {
        public boolean ok;
        public String message;
        public String image_base64;
    }
}
