package com.fleetops.ai;

import java.util.Optional;

public interface AiClient {
    boolean isAvailable();
    String getProviderName();
    String getModelName();
    Optional<String> prompt(String systemInstruction, String userPrompt);

    default Optional<String> promptStrict(String systemInstruction, String userPrompt) {
        return prompt(systemInstruction, userPrompt);
    }
}
