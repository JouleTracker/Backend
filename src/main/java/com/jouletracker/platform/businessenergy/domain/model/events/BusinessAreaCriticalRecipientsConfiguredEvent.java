package com.jouletracker.platform.businessenergy.domain.model.events;

/**
 * Domain event published when a business area is created or updated
 * with one or more critical alert email recipients.
 */
public record BusinessAreaCriticalRecipientsConfiguredEvent(
        Long businessAreaId,
        Long userId
) {
}
