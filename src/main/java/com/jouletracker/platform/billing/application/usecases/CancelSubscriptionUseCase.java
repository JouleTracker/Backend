package com.jouletracker.platform.billing.application.usecases;

import com.jouletracker.platform.billing.application.out.SubscriptionResult;
import com.jouletracker.platform.shared.application.result.ApplicationError;
import com.jouletracker.platform.shared.application.result.Result;
import org.jspecify.annotations.NullMarked;

/**
 * Use case for canceling the authenticated user's active subscription plan.
 */
@NullMarked
public interface CancelSubscriptionUseCase {

    /**
     * Cancels the user's subscription, reverting to the base Starter tier with {@code CANCELED} status.
     *
     * @param userId authenticated user identifier
     * @return updated {@link SubscriptionResult} or conflict error if already canceled
     */
    Result<SubscriptionResult, ApplicationError> handle(Long userId);
}
