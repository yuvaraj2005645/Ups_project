package com.fleetops.controller;

import com.fleetops.dto.ApiResponse;
import com.fleetops.dto.ai.NaturalLanguageQueryDtos;
import com.fleetops.service.OperationsAssistantService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/assistant")
@RequiredArgsConstructor
public class OperationsAssistantController {

    private final OperationsAssistantService operationsAssistantService;

    @PostMapping("/query")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER', 'DRIVER')")
    public ResponseEntity<ApiResponse<NaturalLanguageQueryDtos.Response>> answerQuery(
            @Valid @RequestBody NaturalLanguageQueryDtos.Request request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        NaturalLanguageQueryDtos.Response response =
                operationsAssistantService.answerAuthenticatedQuery(request, userDetails, null);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
