package com.tklens.config;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class AppConfig {

    /**
     * Shared RestClient builder with sane connect/read timeouts so a slow or
     * unreachable AI provider never blocks the AR experience for long.
     */
    @Bean
    public RestClient.Builder tklensRestClientBuilder(TkLensProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) props.getConnectTimeout().toMillis());
        factory.setReadTimeout((int) props.getReadTimeout().toMillis());
        return RestClient.builder().requestFactory(factory);
    }

    @Bean
    public List<String> tklensBanner() {
        return List.of(
                "TK Lens Virtual Showroom ready.",
                "AR preview: open the Showroom and allow camera access.",
                "Vision chain: NVIDIA NIM -> Gemini Vision -> deterministic fallback.");
    }
}