package com.jouletracker.platform.billing.application.out;

import com.jouletracker.platform.billing.domain.model.aggregates.Subscription;
import com.jouletracker.platform.billing.domain.model.valueobjects.SubscriptionPlan;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Locale;

/**
 * Application projection representing a user's current subscription plan (TS-18 / US-46).
 */
@NullMarked
public record SubscriptionResult(
        Long userId,
        @Nullable String plan,
        @Nullable String planCode,
        String status,
        @Nullable Instant currentPeriodStart,
        @Nullable Instant currentPeriodEnd) {

    public static SubscriptionResult fromAggregate(Subscription subscription) {
        SubscriptionPlan activePlan = subscription.getPlan();
        return new SubscriptionResult(
                subscription.getUserId(),
                activePlan != null ? activePlan.name().toLowerCase(Locale.ROOT) : null,
                activePlan != null ? activePlan.name() : null,
                subscription.getStatus().name(),
                subscription.getCurrentPeriodStart(),
                subscription.getCurrentPeriodEnd()
        );
    }
}
