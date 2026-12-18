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

    private RestClient nvidiaClient;
    private RestClient geminiClient;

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
    }

    /**
     * Detect room surfaces in a base64-encoded camera frame, trying providers
     * in order and falling back to a deterministic layout when all fail.
     */
    public SurfaceDetectionResponse detect(String base64Image) {
        String dataUri = toDataUri(base64Image);
        String rawBase64 = stripDataUri(base64Image);

        if (props.getNvidia().isConfigured()) {
            try {
                return detectWithNim(dataUri);
            } catch (Exception ex) {
                log.warn("NVIDIA NIM surface detection failed: {}", ex.getMessage());
            }
        }
        if (props.getGemini().isConfigured()) {
            try {
                return detectWithGemini(rawBase64);
            } catch (Exception ex) {
                log.warn("Gemini Vision surface detection failed: {}", ex.getMessage());
            }
        }
        log.info("Using deterministic fallback layout for surface detection.");
        return fallbackLayout();
    }

    // ------------------------------------------------------------------
    // Provider 1: NVIDIA NIM (OpenAI-compatible chat completions)
    // ------------------------------------------------------------------
    protected SurfaceDetectionResponse detectWithNim(String dataUri) {
        TkLensProperties.Nvidia nvidia = props.getNvidia();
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
                """.formatted(nvidia.getModel(), jsonEscape(DETECTION_PROMPT), dataUri);

        String response = nvidiaClient.post()
                .uri(nvidia.getBaseUrl() + "/chat/completions")
                .header("Authorization", "Bearer " + nvidia.getApiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
                .retrieve()
                .body(String.class);

        JsonNode root = readTree(response);
        String content = root.path("choices").path(0).path("message").path("content").asText();
        return parseSurfaces(content, PROVIDER_NIM);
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