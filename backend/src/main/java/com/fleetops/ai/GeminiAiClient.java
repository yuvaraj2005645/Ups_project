package com.fleetops.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fleetops.exception.AiProviderException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Optional;

@Slf4j
@Component
public class GeminiAiClient implements AiClient {

    private final boolean enabled;
    private final String apiKey;
    private final String model;
    private final RestClient restClient;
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
        this.restClient = RestClient.builder()
                .requestFactory(factory)
                .build();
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
            return invokeGemini(systemInstruction, userPrompt);
        } catch (Exception ex) {
            log.warn("Gemini AI API call failed or timed out ({}). Falling back to local deterministic engine.", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    @Override
    public Optional<String> promptStrict(String systemInstruction, String userPrompt) {
        if (!isAvailable()) {
            return Optional.empty();
        }
        try {
            Optional<String> result = invokeGemini(systemInstruction, userPrompt);
            if (result.isEmpty()) {
                throw new AiProviderException("The AI provider returned an empty response. Please try again.");
            }
            return result;
        } catch (AiProviderException ex) {
            throw ex;
        } catch (Exception ex) {
            // Never log or propagate request details or credentials
            log.warn("Gemini AI strict call failed ({}).", ex.getClass().getSimpleName());
            throw new AiProviderException("The external AI provider is temporarily unavailable or timed out. Please retry.", ex);
        }
    }

    private Optional<String> invokeGemini(String systemInstruction, String userPrompt) throws Exception {
        String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent";

        ObjectNode root = objectMapper.createObjectNode();

        if (systemInstruction != null && !systemInstruction.isBlank()) {
            ObjectNode sysInst = root.putObject("systemInstruction");
            ArrayNode sysParts = sysInst.putArray("parts");
            sysParts.addObject().put("text", systemInstruction);
        }

        ArrayNode contents = root.putArray("contents");
        ObjectNode userContent = contents.addObject();
        userContent.put("role", "user");
        ArrayNode parts = userContent.putArray("parts");
        parts.addObject().put("text", userPrompt);

        ObjectNode genConfig = root.putObject("generationConfig");
        genConfig.put("temperature", 0.2);
        genConfig.put("maxOutputTokens", 2048);

        ResponseEntity<String> response = restClient.post()
                .uri(url)
                .header("x-goog-api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(objectMapper.writeValueAsString(root))
                .retrieve()
                .toEntity(String.class);

        if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
            JsonNode resRoot = objectMapper.readTree(response.getBody());
            JsonNode candidates = resRoot.path("candidates");
            if (candidates.isArray() && !candidates.isEmpty()) {
                JsonNode candidateParts = candidates.get(0).path("content").path("parts");
                if (candidateParts.isArray() && !candidateParts.isEmpty()) {
                    JsonNode textNode = candidateParts.get(0).path("text");
                    if (!textNode.isMissingNode() && !textNode.isNull()) {
                        return Optional.of(textNode.asText());
                    }
                }
            }
        }
        return Optional.empty();
    }
}
