package com.fleetops.service;

import com.fleetops.dto.EmailDispatchResult;
import com.fleetops.dto.UserDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

@Slf4j
final class RegistrationEmailHelper {

    private static final long WAIT_TIMEOUT_MS = 3500L;

    private RegistrationEmailHelper() {
    }

    static void dispatchAfterCommit(
            UserDTO dto,
            Function<UserDTO, CompletableFuture<EmailDispatchResult>> asyncDispatcher
    ) {
        if (dto == null || asyncDispatcher == null) {
            return;
        }
        Runnable action = () -> invokeAndRecordStatus(dto, asyncDispatcher);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    static void runAfterCommit(Runnable action) {
        if (action == null) return;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private static void invokeAndRecordStatus(
            UserDTO dto,
            Function<UserDTO, CompletableFuture<EmailDispatchResult>> asyncDispatcher
    ) {
        try {
            CompletableFuture<EmailDispatchResult> future = asyncDispatcher.apply(dto);
            if (future == null) {
                return;
            }
            EmailDispatchResult result = future.get(WAIT_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            if (result != null) {
                dto.setConfirmationEmailSent(result.isSent());
                dto.setConfirmationEmailStatus(result.getStatus() != null ? result.getStatus().name() : null);
                dto.setConfirmationEmailMessage(result.getMessage());
            }
        } catch (TimeoutException te) {
            log.info("Welcome email queued for background delivery to user ID {}", dto.getId());
            dto.setConfirmationEmailSent(false);
            dto.setConfirmationEmailStatus(EmailDispatchResult.Status.QUEUED.name());
            dto.setConfirmationEmailMessage(EmailDispatchResult.queued().getMessage());
        } catch (Exception ex) {
            log.warn("Unable to dispatch registration confirmation email for user ID {}: {}", dto.getId(), ex.getMessage());
            dto.setConfirmationEmailSent(false);
            dto.setConfirmationEmailStatus(EmailDispatchResult.Status.FAILED.name());
            dto.setConfirmationEmailMessage(EmailDispatchResult.failed().getMessage());
        }
    }
}
