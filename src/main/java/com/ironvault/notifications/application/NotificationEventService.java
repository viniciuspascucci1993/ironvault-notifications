package com.ironvault.notifications.application;

import com.ironvault.notifications.domain.enums.NotificationStatus;
import com.ironvault.notifications.domain.model.NotificationEvent;
import com.ironvault.notifications.domain.port.in.ProcessNotificationEventUseCase;
import com.ironvault.notifications.domain.port.out.NotificationEventRepositoryPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@Slf4j
public class NotificationEventService implements ProcessNotificationEventUseCase {

    // Links que dão acesso à conta: vão no e-mail, mas não ficam gravados no banco
    private static final Set<String> SENSITIVE_KEYS = Set.of("resetLink", "confirmationLink");

    private final NotificationEventRepositoryPort eventRepositoryPort;
    private final EmailDispatcherService emailDispatcherService;

    public NotificationEventService(NotificationEventRepositoryPort eventRepositoryPort,
                                    EmailDispatcherService emailDispatcherService) {
        this.eventRepositoryPort = eventRepositoryPort;
        this.emailDispatcherService = emailDispatcherService;
    }

    @Override
    public void process(NotificationEvent event) {
        event.setId(UUID.randomUUID());
        event.setStatus(NotificationStatus.PENDING);
        event.setCreatedAt(Instant.now());

        Map<String, String> payload = event.getPayload();
        event.setPayload(withoutSensitiveValues(payload));

        NotificationEvent saved = eventRepositoryPort.save(event);

        log.info("Notification event received type={} sourceService={}",
                event.getType(), event.getSourceService());

        emailDispatcherService.dispatch(saved, payload);
    }

    private Map<String, String> withoutSensitiveValues(Map<String, String> payload) {
        Map<String, String> safe = new HashMap<>(payload);
        safe.replaceAll((key, value) -> SENSITIVE_KEYS.contains(key) ? "[removido]" : value);
        return safe;
    }
}
