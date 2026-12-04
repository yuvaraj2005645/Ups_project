package com.fleetops.dto;

import com.fleetops.model.DriverVerificationStatus;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VerifyDriverRequest {
    @NotNull(message = "Verification decision is required")
    private DriverVerificationStatus status;
    private String rejectionReason;
}
