
package com.jouletracker.platform.businessenergy.application.internal.commandservices;

import com.jouletracker.platform.businessenergy.application.commandservices.BusinessAreaCommandService;
import com.jouletracker.platform.businessenergy.domain.model.aggregates.BusinessArea;
import com.jouletracker.platform.businessenergy.domain.model.commands.CreateBusinessAreaCommand;
import com.jouletracker.platform.businessenergy.domain.model.commands.DeleteBusinessAreaCommand;
import com.jouletracker.platform.businessenergy.domain.model.commands.UpdateBusinessAreaCommand;
import com.jouletracker.platform.businessenergy.domain.model.events.BusinessAreaCriticalRecipientsConfiguredEvent;
import com.jouletracker.platform.businessenergy.domain.repositories.BusinessAreaRepository;
import com.jouletracker.platform.shared.application.result.ApplicationError;
import com.jouletracker.platform.shared.application.result.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
@Transactional
public class BusinessAreaCommandServiceImpl
        implements BusinessAreaCommandService {

    private final BusinessAreaRepository businessAreaRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired
    public BusinessAreaCommandServiceImpl(
            BusinessAreaRepository businessAreaRepository,
            ApplicationEventPublisher eventPublisher) {

        this.businessAreaRepository = businessAreaRepository;
        this.eventPublisher = eventPublisher;
    }

    public BusinessAreaCommandServiceImpl(
            BusinessAreaRepository businessAreaRepository) {

        this(businessAreaRepository, null);
    }

    @Override
    public Result<BusinessArea, ApplicationError> handle(
            CreateBusinessAreaCommand command) {

        if (command == null) {
            return Result.failure(
                    ApplicationError.validationError(
                            "command",
                            "Command must be provided"
                    )
            );
        }

        if (command.userId() == null || command.userId() <= 0) {
            return Result.failure(
                    ApplicationError.validationError(
                            "userId",
                            "User identifier must be greater than zero"
                    )
            );
        }

        if (command.name() == null || command.name().isBlank()) {
            return Result.failure(
                    ApplicationError.validationError(
                            "name",
                            "Business area name must not be blank"
                    )
            );
        }

        String normalizedName = command.name().trim();

        if (businessAreaRepository.existsByUserIdAndName(
                command.userId(),
                normalizedName
        )) {
            return Result.failure(
                    ApplicationError.conflict(
                            "BUSINESS_AREA",
                            "A business area with this name already exists"
                    )
            );
        }

        BusinessArea businessArea = new BusinessArea(command);

        try {

            businessArea.replaceNotificationRecipients(
                    command.notificationRecipients()
            );

        } catch (IllegalArgumentException exception) {

            return Result.failure(
                    ApplicationError.validationError(
                            "notificationRecipients",
                            exception.getMessage()
                    )
            );
        }

        BusinessArea savedBusinessArea =
                businessAreaRepository.save(businessArea);

        publishRecipientsConfiguredEventIfPresent(savedBusinessArea);

        return Result.success(savedBusinessArea);
    }

    @Override
    public Result<BusinessArea, ApplicationError> handle(
            UpdateBusinessAreaCommand command) {

        if (command == null) {
            return Result.failure(
                    ApplicationError.validationError(
                            "command",
                            "Command must be provided"
                    )
            );
        }

        if (command.id() == null || command.id() <= 0) {
            return Result.failure(
                    ApplicationError.validationError(
                            "id",
                            "Business area identifier must be greater than zero"
                    )
            );
        }

        if (command.userId() == null || command.userId() <= 0) {
            return Result.failure(
                    ApplicationError.validationError(
                            "userId",
                            "User identifier must be greater than zero"
                    )
            );
        }

        var areaOpt =
                businessAreaRepository.findById(command.id());

        if (areaOpt.isEmpty()) {
            return Result.failure(
                    ApplicationError.notFound(
                            "BUSINESS_AREA",
                            String.valueOf(command.id())
                    )
            );
        }

        BusinessArea area = areaOpt.get();

        if (!Objects.equals(
                area.getUserId(),
                command.userId()
        )) {
            return Result.failure(
                    ApplicationError.notFound(
                            "BUSINESS_AREA",
                            String.valueOf(command.id())
                    )
            );
        }

        if (command.name() != null
                && !command.name().isBlank()) {

            String normalizedName = command.name().trim();

            if (!normalizedName.equalsIgnoreCase(area.getName())
                    && businessAreaRepository.existsByUserIdAndName(
                    area.getUserId(),
                    normalizedName
            )) {

                return Result.failure(
                        ApplicationError.conflict(
                                "BUSINESS_AREA",
                                "A business area with this name already exists"
                        )
                );
            }
        }

        if (command.notificationRecipients() != null) {

            try {

                area.replaceNotificationRecipients(
                        command.notificationRecipients()
                );

            } catch (IllegalArgumentException exception) {

                return Result.failure(
                        ApplicationError.validationError(
                                "notificationRecipients",
                                exception.getMessage()
                        )
                );
            }
        }

        area.updateDetails(
                command.name(),
                command.floor(),
                command.description(),
                command.icon()
        );

        BusinessArea updatedArea =
                businessAreaRepository.save(area);

        publishRecipientsConfiguredEventIfPresent(updatedArea);

        return Result.success(updatedArea);
    }

    @Override
    public Result<Void, ApplicationError> handle(
            DeleteBusinessAreaCommand command) {

        if (command == null) {
            return Result.failure(
                    ApplicationError.validationError(
                            "command",
                            "Command must be provided"
                    )
            );
        }

        if (command.id() == null || command.id() <= 0) {
            return Result.failure(
                    ApplicationError.validationError(
                            "id",
                            "Business area identifier must be greater than zero"
                    )
            );
        }

        if (command.userId() == null || command.userId() <= 0) {
            return Result.failure(
                    ApplicationError.validationError(
                            "userId",
                            "User identifier must be greater than zero"
                    )
            );
        }

        var areaOpt =
                businessAreaRepository.findById(command.id());

        if (areaOpt.isEmpty()) {
            return Result.failure(
                    ApplicationError.notFound(
                            "BUSINESS_AREA",
                            String.valueOf(command.id())
                    )
            );
        }

        BusinessArea area = areaOpt.get();

        // US-32: Prevent deletion of another user's business area.
        if (!Objects.equals(
                area.getUserId(),
                command.userId()
        )) {
            return Result.failure(
                    ApplicationError.notFound(
                            "BUSINESS_AREA",
                            String.valueOf(command.id())
                    )
            );
        }

        businessAreaRepository.deleteById(command.id());

        return Result.success(null);
    }

    private void publishRecipientsConfiguredEventIfPresent(BusinessArea businessArea) {
        if (eventPublisher != null
                && businessArea != null
                && businessArea.hasNotificationRecipients()) {
            eventPublisher.publishEvent(new BusinessAreaCriticalRecipientsConfiguredEvent(
                    businessArea.getId(),
                    businessArea.getUserId()
            ));
        }
    }
}
