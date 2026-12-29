package com.ironvault.notifications.application;

import com.ironvault.notifications.domain.enums.NotificationEventType;
import com.ironvault.notifications.domain.enums.NotificationStatus;
import com.ironvault.notifications.domain.model.EmailSenderMessage;
import com.ironvault.notifications.domain.model.NotificationEvent;
import com.ironvault.notifications.domain.model.NotificationLog;
import com.ironvault.notifications.domain.port.out.EmailSenderPort;
import com.ironvault.notifications.domain.port.out.NotificationEventRepositoryPort;
import com.ironvault.notifications.domain.port.out.NotificationLogRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationEventServiceTest {

    private static final String LINK = "https://auth.teste.local/reset?token=segredo";

    private final NotificationEventRepositoryPort events = mock(NotificationEventRepositoryPort.class);
    private final NotificationLogRepositoryPort logs = mock(NotificationLogRepositoryPort.class);
    private final EmailSenderPort sender = mock(EmailSenderPort.class);
    private final NotificationEventService service = new NotificationEventService(events,
            new EmailDispatcherService(new TemplateNotificationService(), events, logs, sender));

    @BeforeEach
    void setUp() {
        when(events.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void linkVaiNoEmailMasNaoNoBanco() {
        service.process(redefinicaoDeSenha());

        ArgumentCaptor<EmailSenderMessage> email = ArgumentCaptor.forClass(EmailSenderMessage.class);
        verify(sender).send(email.capture());
        assertThat(email.getValue().getHtmlContent()).contains(LINK);

        ArgumentCaptor<NotificationEvent> gravados = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(events, atLeastOnce()).save(gravados.capture());
        assertThat(gravados.getAllValues()).allSatisfy(event -> assertThat(event.getPayload())
                .containsEntry("resetLink", "[removido]")
                .containsEntry("email", "loja@teste.local"));
    }

    @Test
    void erroLongoNaoImpedeRegistrarAFalha() {
        doThrow(new RuntimeException("x".repeat(1000))).when(sender).send(any());
        NotificationEvent event = redefinicaoDeSenha();

        service.process(event);

        ArgumentCaptor<NotificationLog> log = ArgumentCaptor.forClass(NotificationLog.class);
        verify(logs).save(log.capture());
        assertThat(log.getValue().getErrorMessage()).hasSize(255);
        assertThat(event.getStatus()).isEqualTo(NotificationStatus.FAILED);
    }

    private NotificationEvent redefinicaoDeSenha() {
        NotificationEvent event = new NotificationEvent();
        event.setType(NotificationEventType.PASSWORD_RESET);
        event.setSourceService("ironvault-auth");
        event.setPayload(Map.of("email", "loja@teste.local", "resetLink", LINK));
        return event;
    }
}
