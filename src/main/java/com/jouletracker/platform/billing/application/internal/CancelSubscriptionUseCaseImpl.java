package com.jouletracker.platform.billing.application.internal;

import com.jouletracker.platform.billing.application.out.SubscriptionResult;
import com.jouletracker.platform.billing.application.usecases.CancelSubscriptionUseCase;
import com.jouletracker.platform.billing.domain.model.aggregates.Subscription;
import com.jouletracker.platform.billing.domain.repositories.SubscriptionRepository;
import com.jouletracker.platform.shared.application.result.ApplicationError;
import com.jouletracker.platform.shared.application.result.Result;
import org.jspecify.annotations.NullMarked;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cancels the authenticated user's active subscription, clearing the active plan and billing dates
 * and persisting {@code CANCELED} status.
 */
@Service
@NullMarked
public class CancelSubscriptionUseCaseImpl implements CancelSubscriptionUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(CancelSubscriptionUseCaseImpl.class);

    private final SubscriptionRepository subscriptionRepository;

    public CancelSubscriptionUseCaseImpl(SubscriptionRepository subscriptionRepository) {
        this.subscriptionRepository = subscriptionRepository;
    }

    @Override
    @Transactional
    public Result<SubscriptionResult, ApplicationError> handle(Long userId) {
        Subscription subscription = subscriptionRepository.findByUserId(userId)
                .orElse(null);

        if (subscription == null || !subscription.isActive()) {
            return Result.failure(ApplicationError.conflict(
                    "Subscription",
                    "No cuentas con una suscripción activa para cancelar"
            ));
        }

        subscription.cancel();
        Subscription saved = subscriptionRepository.save(subscription);

        LOGGER.info("Canceled active subscription for user {} (plan cleared, status {}).",
                userId, saved.getStatus().name());

        return Result.success(SubscriptionResult.fromAggregate(saved));
    }
}
