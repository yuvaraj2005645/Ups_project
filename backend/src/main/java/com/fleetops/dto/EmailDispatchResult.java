package com.fleetops.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmailDispatchResult {

    public enum Status {
        SENT,
        QUEUED,
        UNAVAILABLE,
        FAILED
    }

    private Status status;
    private boolean sent;
    private String message;

    public static EmailDispatchResult sent() {
        return EmailDispatchResult.builder()
                .status(Status.SENT)
                .sent(true)
                .message("A confirmation email has been sent to your registered email address.")
                .build();
    }

    public static EmailDispatchResult queued() {
        return EmailDispatchResult.builder()
                .status(Status.QUEUED)
                .sent(false)
                .message("A confirmation email has been queued for delivery to your registered email address.")
                .build();
    }

    public static EmailDispatchResult unavailable() {
        return EmailDispatchResult.builder()
                .status(Status.UNAVAILABLE)
                .sent(false)
                .message("Confirmation email could not be sent because the email service is currently unavailable.")
                .build();
    }

    public static EmailDispatchResult failed() {
        return EmailDispatchResult.builder()
                .status(Status.FAILED)
                .sent(false)
                .message("Confirmation email could not be delivered right now.")
                .build();
    }
}
