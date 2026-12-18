package com.vizora.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vizora.config.VizoraProperties;
import com.vizora.domain.SurfaceType;
import com.vizora.dto.SurfaceDetectionResponse;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class VisionAiServiceTest {

    private VizoraProperties props;
    private VisionAiService service;

    private final SurfaceDetectionResponse nimResult = new SurfaceDetectionResponse(
            VisionAiService.PROVIDER_NIM,
            List.of(new SurfaceDetectionResponse.SurfaceRegion(
                    SurfaceType.WALL, 0, 18, 100, 57, 0.92)));

    private final SurfaceDetectionResponse geminiResult = new SurfaceDetectionResponse(
            VisionAiService.PROVIDER_GEMINI,
            List.of(new SurfaceDetectionResponse.SurfaceRegion(
                    SurfaceType.FLOOR, 0, 75, 100, 25, 0.88)));

    @BeforeEach
    void setUp() {
        props = new VizoraProperties();
        // Keys are set so the provider chain is enabled; the actual HTTP calls are
        // stubbed via spy, so no real network traffic happens in these tests.
        props.getNvidia().setApiKey("test-nim-key");
        props.getGemini().setApiKey("test-gemini-key");
        service = spy(new VisionAiService(props, mock(RestClient.Builder.class), new ObjectMapper()));
    }

    @Test
    void prefersNimWhenAvailable() {
        doReturn(nimResult).when(service).detectWithNim(anyString());

        SurfaceDetectionResponse response = service.detect("ZmFrZS1pbWFnZQ==");

        assertThat(response.provider()).isEqualTo(VisionAiService.PROVIDER_NIM);
        verify(service).detectWithNim(anyString());
        verify(service, never()).detectWithGemini(anyString());
    }

    @Test
    void fallsBackToGeminiWhenNimFails() {
        doThrow(new RuntimeException("NIM timeout")).when(service).detectWithNim(anyString());
        doReturn(geminiResult).when(service).detectWithGemini(anyString());

        SurfaceDetectionResponse response = service.detect("ZmFrZS1pbWFnZQ==");

        assertThat(response.provider()).isEqualTo(VisionAiService.PROVIDER_GEMINI);
        assertThat(response.surfaces().get(0).type()).isEqualTo(SurfaceType.FLOOR);
    }

    @Test
    void fallsBackToDeterministicLayoutWhenAllProvidersFail() {
        doThrow(new RuntimeException("NIM down")).when(service).detectWithNim(anyString());
        doThrow(new RuntimeException("Gemini quota exceeded")).when(service).detectWithGemini(anyString());

        SurfaceDetectionResponse response = service.detect("ZmFrZS1pbWFnZQ==");

        assertThat(response.provider()).isEqualTo(VisionAiService.PROVIDER_FALLBACK);
        assertThat(response.surfaces()).hasSize(3);
        assertThat(response.surfaces())
                .extracting(SurfaceDetectionResponse.SurfaceRegion::type)
                .containsExactly(SurfaceType.CEILING, SurfaceType.WALL, SurfaceType.FLOOR);
    }

    @Test
    void fallsBackToDeterministicLayoutWhenNoProvidersConfigured() {
        VizoraProperties emptyProps = new VizoraProperties();
        VisionAiService unconfigured = spy(
                new VisionAiService(emptyProps, mock(RestClient.Builder.class), new ObjectMapper()));

        SurfaceDetectionResponse response = unconfigured.detect("ZmFrZS1pbWFnZQ==");

        assertThat(response.provider()).isEqualTo(VisionAiService.PROVIDER_FALLBACK);
        verify(unconfigured, never()).detectWithNim(anyString());
        verify(unconfigured, never()).detectWithGemini(anyString());
    }

    @Test
    void parsesChattyModelOutputIntoRegions() {
        String chatty = """
                Sure! Here is the analysis:
                [{"type":"wall","x":0,"y":10,"width":100,"height":60,"confidence":0.95},
                 {"type":"FLOOR","x":0,"y":70,"width":100,"height":30,"confidence":1.4}]
                Hope this helps!
                """;

        SurfaceDetectionResponse response = service.parseSurfaces(chatty, VisionAiService.PROVIDER_NIM);

        assertThat(response.surfaces()).hasSize(2);
        assertThat(response.surfaces().get(0).type()).isEqualTo(SurfaceType.WALL);
        // confidence is clamped to [0, 1]
        assertThat(response.surfaces().get(1).confidence()).isEqualTo(1.0);
    }

    @Test
    void rejectsResponseWithoutJsonArray() {
        org.assertj.core.api.Assertions
                .assertThatThrownBy(() -> service.parseSurfaces("no json here", VisionAiService.PROVIDER_NIM))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void handlesDataUriAndRawBase64() {
        assertThat(VisionAiService.toDataUri("abc")).isEqualTo("data:image/jpeg;base64,abc");
        assertThat(VisionAiService.toDataUri("data:image/jpeg;base64,abc")).isEqualTo("data:image/jpeg;base64,abc");
        assertThat(VisionAiService.stripDataUri("data:image/jpeg;base64,abc")).isEqualTo("abc");
        assertThat(VisionAiService.stripDataUri("abc")).isEqualTo("abc");
    }
}