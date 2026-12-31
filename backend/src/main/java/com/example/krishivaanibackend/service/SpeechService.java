package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.exception.TtsUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
public class SpeechService {

    private static final Logger log = LoggerFactory.getLogger(SpeechService.class);
    private static final int TTS_TIMEOUT_SECONDS = 45;

    public record TtsAudio(byte[] audioBytes, String contentType, String engine) {}

    private final RestClient restClient;
    private final String groqApiKey;
    private final String ttsProvider;
    private final String piperBin;
    private final String piperModel;
    private final String piperModelEn;
    private final String piperModelHi;
    private final String piperModelKn;
    private final boolean autoDetectPiper;
    private final String espeakBin;
    private final String ttsBaseUrl;
    private final String ttsApiKey;
    private final String ttsModel;
    private final String ttsVoice;

    public SpeechService(@Value("${spring.ai.openai.api-key:}") String groqApiKey) {
        this(groqApiKey, "auto", "piper", "", "espeak-ng", "", "", "tts-1", "alloy");
    }

    public SpeechService(
            String groqApiKey,
            String ttsProvider,
            String piperBin,
            String piperModel,
            String espeakBin,
            String ttsBaseUrl,
            String ttsApiKey,
            String ttsModel,
            String ttsVoice
    ) {
        this(groqApiKey, ttsProvider, piperBin, piperModel, "", "", "", false,
                espeakBin, ttsBaseUrl, ttsApiKey, ttsModel, ttsVoice,
                RestClient.builder().baseUrl("https://api.groq.com/openai/v1"));
    }

    @Autowired
    public SpeechService(
            @Value("${spring.ai.openai.api-key:}") String groqApiKey,
            @Value("${krishivaani.tts.provider:auto}") String ttsProvider,
            @Value("${krishivaani.tts.piper-bin:piper}") String piperBin,
            @Value("${krishivaani.tts.piper-model:}") String piperModel,
            @Value("${krishivaani.tts.piper-model-en:}") String piperModelEn,
            @Value("${krishivaani.tts.piper-model-hi:}") String piperModelHi,
            @Value("${krishivaani.tts.piper-model-kn:}") String piperModelKn,
            @Value("${krishivaani.tts.auto-detect-piper:true}") boolean autoDetectPiper,
            @Value("${krishivaani.tts.espeak-bin:espeak-ng}") String espeakBin,
            @Value("${krishivaani.tts.base-url:}") String ttsBaseUrl,
            @Value("${krishivaani.tts.api-key:}") String ttsApiKey,
            @Value("${krishivaani.tts.model:tts-1}") String ttsModel,
            @Value("${krishivaani.tts.voice:alloy}") String ttsVoice
    ) {
        this(groqApiKey, ttsProvider, piperBin, piperModel, piperModelEn, piperModelHi, piperModelKn,
                autoDetectPiper, espeakBin, ttsBaseUrl, ttsApiKey, ttsModel, ttsVoice,
                RestClient.builder().baseUrl("https://api.groq.com/openai/v1"));
    }

    SpeechService(
            String groqApiKey,
            String ttsProvider,
            String piperBin,
            String piperModel,
            String piperModelEn,
            String piperModelHi,
            String piperModelKn,
            boolean autoDetectPiper,
            String espeakBin,
            String ttsBaseUrl,
            String ttsApiKey,
            String ttsModel,
            String ttsVoice,
            RestClient.Builder restClientBuilder
    ) {
        this.groqApiKey = groqApiKey;
        this.ttsProvider = ttsProvider != null ? ttsProvider.trim().toLowerCase(Locale.ROOT) : "auto";
        this.piperBin = piperBin != null && !piperBin.isBlank() ? piperBin.trim() : "piper";
        this.piperModel = piperModel != null ? piperModel.trim() : "";
        this.piperModelEn = piperModelEn != null ? piperModelEn.trim() : "";
        this.piperModelHi = piperModelHi != null ? piperModelHi.trim() : "";
        this.piperModelKn = piperModelKn != null ? piperModelKn.trim() : "";
        this.autoDetectPiper = autoDetectPiper;
        this.espeakBin = espeakBin != null && !espeakBin.isBlank() ? espeakBin.trim() : "espeak-ng";
        this.ttsBaseUrl = ttsBaseUrl != null ? ttsBaseUrl.trim().replaceAll("/+$", "") : "";
        this.ttsApiKey = ttsApiKey != null ? ttsApiKey.trim() : "";
        this.ttsModel = ttsModel != null && !ttsModel.isBlank() ? ttsModel.trim() : "tts-1";
        this.ttsVoice = ttsVoice != null && !ttsVoice.isBlank() ? ttsVoice.trim() : "alloy";
        this.restClient = restClientBuilder.build();
    }

    public String transcribe(MultipartFile audioFile, String language) {
        try {
            ByteArrayResource fileResource = new ByteArrayResource(audioFile.getBytes()) {
                @Override
                public String getFilename() {
                    return audioFile.getOriginalFilename() != null ? audioFile.getOriginalFilename() : "audio.webm";
                }
            };

            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("file", fileResource);
            body.add("model", "whisper-large-v3-turbo");
            if (language != null && !language.isBlank() && !"auto".equalsIgnoreCase(language.trim())) {
                body.add("language", language.trim().toLowerCase(Locale.ROOT));
            }

            Map<?, ?> response = restClient.post()
                    .uri("/audio/transcriptions")
                    .header("Authorization", "Bearer " + groqApiKey)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(Map.class);

            return response != null && response.get("text") != null
                    ? String.valueOf(response.get("text")).trim()
                    : "";
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read uploaded audio file", e);
        }
    }

    public TtsAudio synthesize(String text, String language) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Text for speech synthesis cannot be blank.");
        }
        String cleanText = stripMarkdownForSpeech(text);
        String resolvedLang = normalizeLang(language);

        if ("openai-compatible".equals(ttsProvider)) {
            return synthesizeWithOpenAiCompatibleServer(cleanText);
        }
        if ("piper".equals(ttsProvider)) {
            return synthesizeWithPiper(cleanText, resolvedLang);
        }
        if ("espeak".equals(ttsProvider)) {
            return synthesizeWithEspeak(cleanText, resolvedLang);
        }
        if ("windows".equals(ttsProvider)) {
            return synthesizeWithWindowsSapi(cleanText, resolvedLang);
        }

        // Auto-selection order: OpenAI-compatible local TTS -> Piper -> eSpeak-NG -> Windows SAPI
        if (!ttsBaseUrl.isBlank()) {
            try {
                return synthesizeWithOpenAiCompatibleServer(cleanText);
            } catch (Exception ex) {
                log.warn("Configured TTS HTTP server failed, trying local CLI fallback: {}", ex.getMessage());
            }
        }
        String resolvedPiperModel = resolvePiperModel(resolvedLang);
        if (!resolvedPiperModel.isBlank()) {
            try {
                return synthesizeWithPiper(cleanText, resolvedLang);
            } catch (Exception ex) {
                log.warn("Piper TTS failed for lang={}, trying eSpeak-NG fallback: {}", resolvedLang, ex.getMessage());
            }
        }
        try {
            return synthesizeWithEspeak(cleanText, resolvedLang);
        } catch (Exception ex) {
            log.debug("eSpeak-NG TTS unavailable: {}", ex.getMessage());
        }
        if (isWindowsOs()) {
            try {
                return synthesizeWithWindowsSapi(cleanText, resolvedLang);
            } catch (Exception ex) {
                log.debug("Windows SAPI TTS unavailable: {}", ex.getMessage());
            }
        }

        throw new TtsUnavailableException(
                "No open-source TTS engine (Piper, eSpeak-NG, or configured TTS server) is available on this host."
        );
    }

    private TtsAudio synthesizeWithOpenAiCompatibleServer(String cleanText) {
        if (ttsBaseUrl.isBlank()) {
            throw new TtsUnavailableException("krishivaani.tts.base-url is not configured.");
        }
        RestClient ttsClient = RestClient.builder().baseUrl(ttsBaseUrl).build();
        RestClient.RequestBodySpec spec = ttsClient.post()
                .uri("/audio/speech")
                .contentType(MediaType.APPLICATION_JSON);
        if (!ttsApiKey.isBlank()) {
            spec = spec.header("Authorization", "Bearer " + ttsApiKey);
        }
        byte[] bytes = spec
                .body(Map.of(
                        "model", ttsModel,
                        "voice", ttsVoice,
                        "input", cleanText,
                        "response_format", "wav"
                ))
                .retrieve()
                .body(byte[].class);
        if (bytes == null || bytes.length == 0) {
            throw new TtsUnavailableException("TTS server returned empty audio payload.");
        }
        return new TtsAudio(bytes, "audio/wav", "openai-compatible");
    }

    private TtsAudio synthesizeWithPiper(String cleanText, String lang) {
        String modelPath = resolvePiperModel(lang);
        if (modelPath.isBlank()) {
            throw new TtsUnavailableException("krishivaani.tts.piper-model is not configured.");
        }
        String binPath = resolvePiperExecutable();
        Path tempOut = null;
        Path tempIn = null;
        try {
            tempOut = Files.createTempFile("kv-piper-", ".wav");
            tempIn = Files.createTempFile("kv-piper-input-", ".txt");
            // Piper on Windows decodes pipe/stdin using the ANSI code page, which
            // corrupts UTF-8 Indic text (Kannada/Hindi). Passing a UTF-8 input file
            // via --input_file avoids the stdin codec entirely.
            Files.writeString(tempIn, cleanText, StandardCharsets.UTF_8);
            byte[] audio = runCommandAndReadFile(
                    List.of(binPath, "--model", modelPath,
                            "--input_file", tempIn.toAbsolutePath().toString(),
                            "--output_file", tempOut.toAbsolutePath().toString()),
                    null,
                    tempOut
            );
            return new TtsAudio(audio, "audio/wav", "piper");
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new TtsUnavailableException("Piper TTS execution failed: " + ex.getMessage(), ex);
        } finally {
            deleteQuietly(tempOut);
            deleteQuietly(tempIn);
        }
    }

    String resolvePiperModel(String lang) {
        String explicit = switch (normalizeLang(lang)) {
            case "hi" -> !piperModelHi.isBlank() ? piperModelHi : piperModel;
            case "kn" -> !piperModelKn.isBlank() ? piperModelKn : piperModel;
            default -> !piperModelEn.isBlank() ? piperModelEn : piperModel;
        };
        if (!explicit.isBlank()) {
            return explicit;
        }
        if (!autoDetectPiper) {
            return "";
        }
        String fileName = switch (normalizeLang(lang)) {
            case "hi" -> "hi_IN-pratham-medium.onnx";
            case "kn" -> "kn_IN-google-medium.onnx";
            default -> "en_US-lessac-low.onnx";
        };
        for (Path candidate : List.of(
                Path.of("models", "piper", fileName),
                Path.of("backend", "models", "piper", fileName)
        )) {
            if (Files.isRegularFile(candidate)) {
                return candidate.toAbsolutePath().toString();
            }
        }
        return "";
    }

    String resolvePiperExecutable() {
        if (!"piper".equals(piperBin)) {
            return piperBin;
        }
        for (Path candidate : List.of(
                Path.of("..", "research", ".venv", "Scripts", "piper.exe"),
                Path.of("research", ".venv", "Scripts", "piper.exe"),
                Path.of("..", "research", ".venv", "bin", "piper"),
                Path.of("research", ".venv", "bin", "piper")
        )) {
            if (Files.isRegularFile(candidate)) {
                return candidate.toAbsolutePath().toString();
            }
        }
        return piperBin;
    }

    private TtsAudio synthesizeWithEspeak(String cleanText, String lang) {
        String voice = switch (lang) {
            case "hi" -> "hi";
            case "kn" -> "kn";
            default -> "en";
        };
        Path tempOut = null;
        try {
            tempOut = Files.createTempFile("kv-espeak-", ".wav");
            byte[] audio = runCommandAndReadFile(
                    List.of(espeakBin, "-v", voice, "-w", tempOut.toAbsolutePath().toString(), "--stdin"),
                    cleanText,
                    tempOut
            );
            return new TtsAudio(audio, "audio/wav", "espeak-ng");
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new TtsUnavailableException("eSpeak-NG TTS execution failed: " + ex.getMessage(), ex);
        } finally {
            deleteQuietly(tempOut);
        }
    }

    private TtsAudio synthesizeWithWindowsSapi(String cleanText, String lang) {
        if (!"en".equals(lang)) {
            throw new TtsUnavailableException("Windows SAPI fallback supports English output only.");
        }
        Path tempOut = null;
        Path tempTxt = null;
        try {
            tempOut = Files.createTempFile("kv-sapi-", ".wav");
            tempTxt = Files.createTempFile("kv-sapi-input-", ".txt");
            Files.writeString(tempTxt, cleanText, StandardCharsets.UTF_8);

            String psScript = String.format(
                    "Add-Type -AssemblyName System.Speech; "
                            + "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; "
                            + "try { "
                            + "$s.SetOutputToWaveFile('%s'); "
                            + "$t = [System.IO.File]::ReadAllText('%s', [System.Text.Encoding]::UTF8); "
                            + "$s.Speak($t); "
                            + "} finally { $s.Dispose() }",
                    tempOut.toAbsolutePath().toString().replace("'", "''"),
                    tempTxt.toAbsolutePath().toString().replace("'", "''")
            );
            ProcessBuilder pb = new ProcessBuilder(
                    "powershell", "-NoProfile", "-NonInteractive", "-Command", psScript
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();
            boolean finished = process.waitFor(TTS_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new TtsUnavailableException("Windows SAPI TTS timed out.");
            }
            if (process.exitValue() != 0) {
                throw new TtsUnavailableException("Windows SAPI TTS exited with code " + process.exitValue());
            }
            byte[] bytes = Files.readAllBytes(tempOut);
            if (bytes.length <= 44) {
                throw new TtsUnavailableException("Windows SAPI produced empty WAV output.");
            }
            return new TtsAudio(bytes, "audio/wav", "windows-sapi");
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new TtsUnavailableException("Windows SAPI TTS failed: " + ex.getMessage(), ex);
        } finally {
            deleteQuietly(tempOut);
            deleteQuietly(tempTxt);
        }
    }

    private byte[] runCommandAndReadFile(List<String> command, String stdinText, Path outputFile)
            throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(command);
        if (stdinText != null) {
            // Ensure Python-based CLIs decode piped text as UTF-8 on Windows.
            pb.environment().put("PYTHONUTF8", "1");
            pb.environment().put("PYTHONIOENCODING", "utf-8");
        }
        pb.redirectErrorStream(true);
        Process process = pb.start();
        try (OutputStream os = process.getOutputStream()) {
            if (stdinText != null) {
                os.write(stdinText.getBytes(StandardCharsets.UTF_8));
                os.flush();
            }
        }
        // Drain merged stdout/stderr so verbose TTS logs cannot fill the OS pipe buffer and stall waitFor().
        final byte[][] processLogs = new byte[1][];
        Thread logDrainer = new Thread(() -> {
            try {
                processLogs[0] = process.getInputStream().readAllBytes();
            } catch (IOException ignored) {
                processLogs[0] = new byte[0];
            }
        }, "kv-tts-log-drain");
        logDrainer.setDaemon(true);
        logDrainer.start();

        boolean finished = process.waitFor(TTS_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new IOException("TTS process timed out");
        }
        logDrainer.join(1000);
        if (process.exitValue() != 0) {
            String err = processLogs[0] != null ? new String(processLogs[0], StandardCharsets.UTF_8) : "";
            throw new IOException("TTS process exited with code " + process.exitValue() + ": " + err);
        }
        byte[] bytes = Files.readAllBytes(outputFile);
        if (bytes.length <= 44) {
            throw new IOException("TTS process produced empty audio output");
        }
        return bytes;
    }

    static String stripMarkdownForSpeech(String text) {
        return text
                .replaceAll("(?m)^#{1,6}\\s+", "")
                .replaceAll("\\*\\*(.*?)\\*\\*", "$1")
                .replaceAll("(?m)^[•\\-*]\\s+", "")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static String normalizeLang(String language) {
        if (language == null || language.isBlank()) return "en";
        String lower = language.trim().toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "hi", "kn", "en" -> lower;
            default -> "en";
        };
    }

    private static boolean isWindowsOs() {
        String os = System.getProperty("os.name", "");
        return os.toLowerCase(Locale.ROOT).contains("win");
    }

    private static void deleteQuietly(Path p) {
        if (p != null) {
            try {
                Files.deleteIfExists(p);
            } catch (IOException ignored) {
            }
        }
    }
}
