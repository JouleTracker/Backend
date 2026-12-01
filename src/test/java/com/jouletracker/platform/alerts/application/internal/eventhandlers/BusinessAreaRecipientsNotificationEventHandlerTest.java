package com.jouletracker.platform.alerts.application.internal.eventhandlers;

import com.jouletracker.platform.alerts.domain.model.aggregates.NotificationPreferences;
import com.jouletracker.platform.alerts.domain.repositories.NotificationPreferencesRepository;
import com.jouletracker.platform.businessenergy.domain.model.events.BusinessAreaCriticalRecipientsConfiguredEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BusinessAreaRecipientsNotificationEventHandlerTest {

    @Mock
    private NotificationPreferencesRepository preferencesRepository;

    @InjectMocks
    private BusinessAreaRecipientsNotificationEventHandler eventHandler;

    @Test
    void shouldEnableEmailPreferencesWhenUserHasNoSavedPreferencesYet() {
        when(preferencesRepository.findByUserId(2L)).thenReturn(Optional.empty());

        eventHandler.on(new BusinessAreaCriticalRecipientsConfiguredEvent(10L, 2L));

        ArgumentCaptor<NotificationPreferences> captor = ArgumentCaptor.forClass(NotificationPreferences.class);
        verify(preferencesRepository).save(captor.capture());
        assertEquals(2L, captor.getValue().getUserId());
        assertTrue(captor.getValue().isEmailEnabled());
        assertFalse(captor.getValue().isWhatsappEnabled());
    }

    @Test
    void shouldPreserveExplicitUserOptOutWhenPreferencesAlreadyExist() {
        NotificationPreferences optOut = new NotificationPreferences(2L, false, false);
        when(preferencesRepository.findByUserId(2L)).thenReturn(Optional.of(optOut));

        eventHandler.on(new BusinessAreaCriticalRecipientsConfiguredEvent(10L, 2L));

        verify(preferencesRepository, never()).save(any());
    }
}
