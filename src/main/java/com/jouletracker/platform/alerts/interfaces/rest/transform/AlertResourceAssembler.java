package com.jouletracker.platform.alerts.interfaces.rest.transform;

import com.jouletracker.platform.alerts.domain.model.aggregates.Alert;
import com.jouletracker.platform.alerts.domain.model.entities.AlertSummary;
import com.jouletracker.platform.alerts.domain.services.AlertLocalizer;
import com.jouletracker.platform.alerts.interfaces.rest.resources.AlertResource;
import com.jouletracker.platform.alerts.interfaces.rest.resources.AlertSummaryResource;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Assembler converting Alert aggregates and AlertSummary read-models into REST resources.
 */
public final class AlertResourceAssembler {

    private AlertResourceAssembler() {
    }

    public static AlertResource toResourceFromEntity(Alert alert) {
        return toResourceFromEntity(alert, AlertLocalizer.DEFAULT_LOCALE);
    }

    public static AlertResource toResourceFromEntity(Alert alert, @Nullable Locale locale) {
        if (alert == null) {
            return null;
        }
        Locale resolvedLocale = locale != null ? locale : AlertLocalizer.DEFAULT_LOCALE;
        LocalDateTime createdAt = alert.getCreatedAt() != null ? alert.getCreatedAt() : LocalDateTime.now();
        String localizedTitle = AlertLocalizer.localizeTitle(alert.getTitle(), resolvedLocale);
        String localizedDescription = AlertLocalizer.localizeDescription(alert.getDescription(), resolvedLocale);

        return new AlertResource(
                alert.getId(),
                alert.getUserId(),
                alert.getSensorId(),
                alert.getDeviceId(),
                localizedTitle,
                localizedDescription,
                localizedDescription,
                AlertLocalizer.formatTimeAgo(createdAt, resolvedLocale),
                createdAt.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                alert.getSeverity() != null ? alert.getSeverity().getCode() : "warning",
                AlertLocalizer.localizeSeverityLabel(alert.getSeverity(), resolvedLocale),
                AlertLocalizer.localizeRecommendedAction(alert, resolvedLocale),
                alert.getActionUrl(),
                alert.isRead(),
                AlertLocalizer.localizeStatus(alert.getStatus(), resolvedLocale)
        );
    }

    public static AlertSummaryResource toSummaryResourceFromEntity(AlertSummary summary) {
        if (summary == null) {
            return null;
        }
        return new AlertSummaryResource(
                summary.userId(),
                summary.totalCount(),
                summary.activeCount(),
                summary.resolvedCount()
        );
    }
}
