package com.tklens.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tklens.config.TkLensProperties;
import com.tklens.domain.SurfaceType;
import com.tklens.dto.SurfaceDetectionResponse;
import com.tklens.dto.SurfaceDetectionResponse.SurfaceRegion;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AI surface-detection orchestration with graceful degradation:
 *
 * <pre>
 *   NVIDIA NIM Vision  ->  Google Gemini Vision  ->  Deterministic fallback layout
 * </pre>
 *
 * Every provider returns bounding regions in frame-percentage coordinates
 * (0-100) so the client canvas can scale them to any resolution.
 */
@Service
public class VisionAiService {

    private static final Logger log = LoggerFactory.getLogger(VisionAiService.class);

    static final String PROVIDER_NIM = "NVIDIA_NIM";
    static final String PROVIDER_GEMINI = "GEMINI_VISION";
    static final String PROVIDER_CLAUDE = "ANTHROPIC_CLAUDE";
    static final String PROVIDER_FALLBACK = "DETERMINISTIC_FALLBACK";

    private static final String DETECTION_PROMPT = """
            You are a room-surface detection engine for an AR paint/tiling app.
            Analyze the image and identify the WALL, FLOOR and CEILING regions.
            Respond with ONLY a JSON array, no markdown, shaped exactly like:
            [{"type":"WALL","x":0,"y":18,"width":100,"height":57,"confidence":0.9},
             {"type":"CEILING","x":0,"y":0,"width":100,"height":18,"confidence":0.9},
             {"type":"FLOOR","x":0,"y":75,"width":100,"height":25,"confidence":0.9}]
            x, y, width, height are percentages (0-100) of the image dimensions.
            confidence is between 0 and 1. Include only surfaces actually visible.
            """;

    private final TkLensProperties props;
    private final ObjectMapper objectMapper;
    private final RestClient.Builder restClientBuilder;

    private static final int DEFAULT_RPM_LIMIT = 30;
    private static final int DEFAULT_TPM_LIMIT = 100_000;
    private static final int ESTIMATED_TOKENS_PER_REQUEST = 1_500;

    private final Map<String, Deque<long[]>> providerUsage = new ConcurrentHashMap<>();
    private RestClient nvidiaClient;
    private RestClient geminiClient;
    private RestClient anthropicClient;
    private RestClient customClient;

    public VisionAiService(TkLensProperties props,
                           RestClient.Builder restClientBuilder,
                           ObjectMapper objectMapper) {
        this.props = props;
        this.restClientBuilder = restClientBuilder;
        this.objectMapper = objectMapper;
        initClients();
    }

    private void initClients() {
        if (props.getNvidia().isConfigured()) {
            this.nvidiaClient = restClientBuilder.build();
        }
        if (props.getGemini().isConfigured()) {
            this.geminiClient = restClientBuilder.build();
        }
        if (props.getAnthropic().isConfigured()) {
            this.anthropicClient = restClientBuilder.build();
        }
        if (props.getCustom().isConfigured()) {
            this.customClient = restClientBuilder.build();
        }
    }

    /**
     * Detect room surfaces in a base64-encoded camera frame, trying providers
     * in order and falling back to a deterministic layout when all fail.
     */
    public SurfaceDetectionResponse detect(String base64Image) {
        String dataUri = toDataUri(base64Image);
        String rawBase64 = stripDataUri(base64Image);

        if (props.getNvidia().isConfigured()) {
            SurfaceDetectionResponse res = tryProvider(PROVIDER_NIM, () -> detectWithNim(dataUri));
            if (res != null) return res;
        }
        if (props.getGemini().isConfigured()) {
            SurfaceDetectionResponse res = tryProvider(PROVIDER_GEMINI, () -> detectWithGemini(rawBase64));
            if (res != null) return res;
        }
        if (props.getAnthropic().isConfigured()) {
            SurfaceDetectionResponse res = tryProvider(PROVIDER_CLAUDE, () -> detectWithClaude(rawBase64));
            if (res != null) return res;
        }
        if (props.getCustom().isConfigured()) {
            SurfaceDetectionResponse res = tryProvider(props.getCustom().getName(), () -> detectWithCustom(dataUri));
            if (res != null) return res;
        }
        log.info("All AI vision providers unavailable or rate-limited; using deterministic fallback layout.");
        return fallbackLayout();
    }

    private SurfaceDetectionResponse tryProvider(String provider, java.util.function.Supplier<SurfaceDetectionResponse> call) {
        if (!allowRequest(provider)) {
            log.warn("Skipping {} — RPM ({}) or TPM ({}) limit reached.", provider, DEFAULT_RPM_LIMIT, DEFAULT_TPM_LIMIT);
            return null;
        }
        try {
            return call.get();
        } catch (RestClientResponseException ex) {
            log.warn("{} failed with HTTP {} ({}); falling back to next provider.",
                    provider, ex.getStatusCode().value(), ex.getStatusText());
        } catch (Exception ex) {
            log.warn("{} surface detection failed: {}; falling back to next provider.",
                    provider, ex.getMessage());
        }
        return null;
    }

    private boolean allowRequest(String provider) {
        long now = Instant.now().toEpochMilli();
        long windowStart = now - 60_000L;
        Deque<long[]> history = providerUsage.computeIfAbsent(provider, k -> new ArrayDeque<>());
        synchronized (history) {
            while (!history.isEmpty() && history.peekFirst()[0] < windowStart) {
                history.pollFirst();
            }
            int rpm = history.size();
            long tpm = 0;
            for (long[] entry : history) {
                tpm += entry[1];
            }
            if (rpm >= DEFAULT_RPM_LIMIT || tpm + ESTIMATED_TOKENS_PER_REQUEST > DEFAULT_TPM_LIMIT) {
                return false;
            }
            history.addLast(new long[]{now, ESTIMATED_TOKENS_PER_REQUEST});
            return true;
        }
    }

    // ------------------------------------------------------------------
    // Provider 1: NVIDIA NIM (OpenAI-compatible chat completions)
    // ------------------------------------------------------------------
    protected SurfaceDetectionResponse detectWithNim(String dataUri) {
        TkLensProperties.Nvidia nvidia = props.getNvidia();
        return detectWithOpenAiCompatible(
                nvidiaClient, nvidia.getBaseUrl(), nvidia.getApiKey(),
                nvidia.getModel(), PROVIDER_NIM, dataUri);
    }

    protected SurfaceDetectionResponse detectWithCustom(String dataUri) {
        TkLensProperties.Custom custom = props.getCustom();
        return detectWithOpenAiCompatible(
                customClient, custom.getBaseUrl(), custom.getApiKey(),
                custom.getModel(), custom.getName(), dataUri);
    }

    protected SurfaceDetectionResponse detectWithClaude(String rawBase64) {
        TkLensProperties.Anthropic anthropic = props.getAnthropic();
        String requestBody = """
                {
                  "model": "%s",
                  "max_tokens": 512,
                  "messages": [
                    {
                      "role": "user",
                      "content": [
                        {
                          "type": "image",
                          "source": {
                            "type": "base64",
                            "media_type": "image/jpeg",
                            "data": "%s"
                          }
                        },
                        {"type": "text", "text": %s}
                      ]
                    }
                  ]
                }
                """.formatted(anthropic.getModel(), rawBase64, jsonEscape(DETECTION_PROMPT));

        String response = anthropicClient.post()
                .uri(anthropic.getBaseUrl() + "/messages")
                .header("x-api-key", anthropic.getApiKey())
                .header("anthropic-version", "2023-06-01")
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
                .retrieve()
                .body(String.class);

        JsonNode root = readTree(response);
        String content = root.path("content").path(0).path("text").asText();
        return parseSurfaces(content, PROVIDER_CLAUDE);
    }

    private SurfaceDetectionResponse detectWithOpenAiCompatible(
            RestClient client, String baseUrl, String apiKey,
            String model, String providerName, String dataUri) {
        String requestBody = """
                {
                  "model": "%s",
                  "messages": [
                    {
                      "role": "user",
                      "content": [
                        {"type": "text", "text": %s},
                        {"type": "image_url", "image_url": {"url": "%s"}}
                      ]
                    }
                  ],
                  "max_tokens": 512,
                  "temperature": 0.1
                }
                """.formatted(model, jsonEscape(DETECTION_PROMPT), dataUri);

        String response = client.post()
                .uri(baseUrl + "/chat/completions")
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
                .retrieve()
                .body(String.class);

        JsonNode root = readTree(response);
        String content = root.path("choices").path(0).path("message").path("content").asText();
        return parseSurfaces(content, providerName);
    }

    // ------------------------------------------------------------------
    // Provider 2: Google Gemini Vision
    // ------------------------------------------------------------------
    protected SurfaceDetectionResponse detectWithGemini(String rawBase64) {
        TkLensProperties.Gemini gemini = props.getGemini();
        String requestBody = """
                {
                  "contents": [{
                    "parts": [
                      {"text": %s},
                      {"inline_data": {"mime_type": "image/jpeg", "data": "%s"}}
                    ]
                  }],
                  "generationConfig": {"temperature": 0.1, "maxOutputTokens": 512}
                }
                """.formatted(jsonEscape(DETECTION_PROMPT), rawBase64);

        String response = geminiClient.post()
                .uri(gemini.getBaseUrl() + "/models/{model}:generateContent?key={key}",
                        gemini.getModel(), gemini.getApiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
                .retrieve()
                .body(String.class);

        JsonNode root = readTree(response);
        String content = root.path("candidates").path(0)
                .path("content").path("parts").path(0).path("text").asText();
        return parseSurfaces(content, PROVIDER_GEMINI);
    }

    // ------------------------------------------------------------------
    // Provider 3: Deterministic fallback (typical interior perspective)
    // ------------------------------------------------------------------
    protected SurfaceDetectionResponse fallbackLayout() {
        List<SurfaceRegion> surfaces = List.of(
                new SurfaceRegion(SurfaceType.CEILING, 0, 0, 100, 18, 0.55),
                new SurfaceRegion(SurfaceType.WALL, 0, 18, 100, 57, 0.60),
                new SurfaceRegion(SurfaceType.FLOOR, 0, 75, 100, 25, 0.55));
        return new SurfaceDetectionResponse(PROVIDER_FALLBACK, surfaces);
    }

    // ------------------------------------------------------------------
    // Parsing helpers
    // ------------------------------------------------------------------
    SurfaceDetectionResponse parseSurfaces(String modelOutput, String provider) {
        String json = extractJsonArray(modelOutput);
        List<SurfaceRegion> regions = new ArrayList<>();
        try {
            JsonNode array = objectMapper.readTree(json);
            for (JsonNode node : array) {
                SurfaceType type = SurfaceType.valueOf(node.path("type").asText().toUpperCase());
                double x = clamp(node.path("x").asDouble(0), 0, 100);
                double y = clamp(node.path("y").asDouble(0), 0, 100);
                double w = clamp(node.path("width").asDouble(0), 0, 100);
                double h = clamp(node.path("height").asDouble(0), 0, 100);
                double conf = clamp(node.path("confidence").asDouble(0.7), 0, 1);
                if (w > 0 && h > 0) {
                    regions.add(new SurfaceRegion(type, x, y, w, h, conf));
                }
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Could not parse provider surface JSON: " + ex.getMessage(), ex);
        }
        if (regions.isEmpty()) {
            throw new IllegalStateException("Provider returned no usable surface regions");
        }
        return new SurfaceDetectionResponse(provider, regions);
    }

    /** Extracts the first JSON array from possibly chatty model output. */
    static String extractJsonArray(String text) {
        if (text == null) {
            throw new IllegalStateException("Empty provider response");
        }
        int start = text.indexOf('[');
        int end = text.lastIndexOf(']');
        if (start < 0 || end <= start) {
            throw new IllegalStateException("No JSON array found in provider response");
        }
        return text.substring(start, end + 1);
    }

    private JsonNode readTree(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            throw new IllegalStateException("Invalid JSON from provider", ex);
        }
    }

    static String toDataUri(String image) {
        return image.startsWith("data:") ? image : "data:image/jpeg;base64," + image;
    }

    static String stripDataUri(String image) {
        int comma = image.indexOf(',');
        return image.startsWith("data:") && comma >= 0 ? image.substring(comma + 1) : image;
    }

    private static String jsonEscape(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "") + "\"";
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}