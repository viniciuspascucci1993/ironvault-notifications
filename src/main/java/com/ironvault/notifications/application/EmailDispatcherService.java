package com.ironvault.notifications.application;

import com.ironvault.notifications.domain.enums.NotificationChannel;
import com.ironvault.notifications.domain.enums.NotificationStatus;
import com.ironvault.notifications.domain.model.NotificationEvent;
import com.ironvault.notifications.domain.model.NotificationLog;
import com.ironvault.notifications.domain.port.out.EmailSenderPort;
import com.ironvault.notifications.domain.port.out.NotificationEventRepositoryPort;
import com.ironvault.notifications.domain.port.out.NotificationLogRepositoryPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
public class EmailDispatcherService {

    private static final int MAX_ERROR_LENGTH = 255;

    private final TemplateNotificationService templateNotificationService;
    private final NotificationEventRepositoryPort eventRepositoryPort;
    private final NotificationLogRepositoryPort logRepositoryPort;
    private final EmailSenderPort emailSenderPort;

    public EmailDispatcherService(TemplateNotificationService templateNotificationService,
                                  NotificationEventRepositoryPort eventRepositoryPort,
                                  NotificationLogRepositoryPort logRepositoryPort,
                                  EmailSenderPort emailSenderPort) {
        this.templateNotificationService = templateNotificationService;
        this.eventRepositoryPort = eventRepositoryPort;
        this.logRepositoryPort = logRepositoryPort;
        this.emailSenderPort = emailSenderPort;
    }

    /**
     * @param event   evento já gravado, sem os valores sensíveis
     * @param payload dados completos, usados só para montar o e-mail
     */
    public void dispatch(NotificationEvent event, Map<String, String> payload) {

        NotificationLog notificationLog  = new NotificationLog(
                UUID.randomUUID(),
                event.getId(),
                NotificationChannel.EMAIL,
                NotificationStatus.PENDING,
                event.getPayload().get("email"),
                null,
                Instant.now(),
                null
        );

        try {
            var emailMessage = templateNotificationService.build(new NotificationEvent(
                    event.getId(), event.getType(), event.getStatus(), event.getSourceService(),
                    payload, event.getCreatedAt(), null));
            emailSenderPort.send(emailMessage);

            notificationLog .setStatus(NotificationStatus.SENT);
            notificationLog .setSentAt(Instant.now());

            event.setStatus(NotificationStatus.SENT);
            event.setProcessedAt(Instant.now());
            eventRepositoryPort.save(event);

            logRepositoryPort.save(notificationLog);

            log.info("Email dispatched eventId={} type={} recipient={}",
                    event.getId(), event.getType(), notificationLog .getRecipient());

        } catch (Exception ex) {
            notificationLog .setStatus(NotificationStatus.FAILED);
            notificationLog .setErrorMessage(truncate(ex.getMessage()));
            logRepositoryPort.save(notificationLog );

            event.setStatus(NotificationStatus.FAILED);
            event.setProcessedAt(Instant.now());
            eventRepositoryPort.save(event);

            log.error("Email dispatch failed eventId={} reason={}",
                    event.getId(), ex.getMessage());
        }

    }

    private String truncate(String message) {
        return message == null || message.length() <= MAX_ERROR_LENGTH
                ? message
                : message.substring(0, MAX_ERROR_LENGTH);
    }
}
