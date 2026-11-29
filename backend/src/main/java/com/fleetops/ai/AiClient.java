package com.fleetops.ai;

import java.util.Optional;

public interface AiClient {
    boolean isAvailable();
    String getProviderName();
    String getModelName();
    Optional<String> prompt(String systemInstruction, String userPrompt);
}
