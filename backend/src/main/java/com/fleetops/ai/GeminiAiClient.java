package com.fleetops.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;

@Slf4j
@Component
public class GeminiAiClient implements AiClient {

    private final boolean enabled;
    private final String apiKey;
    private final String model;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public GeminiAiClient(
            @Value("${fleetops.ai.enabled:true}") boolean enabled,
            @Value("${fleetops.ai.api-key:}") String apiKey,
            @Value("${fleetops.ai.model:gemini-2.5-flash}") String model,
            @Value("${fleetops.ai.timeout-ms:10000}") int timeoutMs,
            ObjectMapper objectMapper
    ) {
        this.enabled = enabled;
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.model = model != null && !model.isBlank() ? model.trim() : "gemini-2.5-flash";
        this.objectMapper = objectMapper;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        this.restTemplate = new RestTemplate(factory);
    }

    @Override
    public boolean isAvailable() {
        return enabled && !apiKey.isEmpty();
    }

    @Override
    public String getProviderName() {
        return isAvailable() ? "Google Gemini" : "FleetOps Local Engine";
    }

    @Override
    public String getModelName() {
        return isAvailable() ? model : "rule-based-deterministic-v1";
    }

    @Override
    public Optional<String> prompt(String systemInstruction, String userPrompt) {
        if (!isAvailable()) {
            return Optional.empty();
        }

        try {
            String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + apiKey;

            ObjectNode root = objectMapper.createObjectNode();

            // System instruction if present
            if (systemInstruction != null && !systemInstruction.isBlank()) {
                ObjectNode sysInst = root.putObject("systemInstruction");
                ArrayNode sysParts = sysInst.putArray("parts");
                sysParts.addObject().put("text", systemInstruction);
            }

            // User prompt
            ArrayNode contents = root.putArray("contents");
            ObjectNode userContent = contents.addObject();
            userContent.put("role", "user");
            ArrayNode parts = userContent.putArray("parts");
            parts.addObject().put("text", userPrompt);

            // Generation config
            ObjectNode genConfig = root.putObject("generationConfig");
            genConfig.put("temperature", 0.2);
            genConfig.put("maxOutputTokens", 2048);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            HttpEntity<String> entity = new HttpEntity<>(objectMapper.writeValueAsString(root), headers);
            ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                JsonNode resRoot = objectMapper.readTree(response.getBody());
                JsonNode candidates = resRoot.path("candidates");
                if (candidates.isArray() && !candidates.isEmpty()) {
                    JsonNode textNode = candidates.get(0).path("content").path("parts").get(0).path("text");
                    if (!textNode.isMissingNode()) {
                        return Optional.of(textNode.asText());
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("Gemini AI API call failed or timed out. Falling back to local deterministic engine: {}", ex.getMessage());
        }

        return Optional.empty();
    }
}
