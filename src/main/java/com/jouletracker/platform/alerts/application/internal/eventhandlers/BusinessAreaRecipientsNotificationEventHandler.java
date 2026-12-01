package com.jouletracker.platform.alerts.application.internal.eventhandlers;

import com.jouletracker.platform.alerts.domain.model.aggregates.NotificationPreferences;
import com.jouletracker.platform.alerts.domain.repositories.NotificationPreferencesRepository;
import com.jouletracker.platform.businessenergy.domain.model.events.BusinessAreaCriticalRecipientsConfiguredEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Ensures critical alert email delivery is enabled by default when a user configures
 * critical alert recipients on a business area and has not explicitly saved
 * notification preferences yet (preserves explicit US-38 opt-out choices).
 */
@Component
public class BusinessAreaRecipientsNotificationEventHandler {

    private final NotificationPreferencesRepository preferencesRepository;

    public BusinessAreaRecipientsNotificationEventHandler(
            NotificationPreferencesRepository preferencesRepository) {
        this.preferencesRepository = preferencesRepository;
    }

    @EventListener
    public void on(BusinessAreaCriticalRecipientsConfiguredEvent event) {
        if (event == null || event.userId() == null || event.userId() <= 0) {
            return;
        }
        if (preferencesRepository.findByUserId(event.userId()).isEmpty()) {
            preferencesRepository.save(new NotificationPreferences(event.userId(), true, false));
        }
    }
}
