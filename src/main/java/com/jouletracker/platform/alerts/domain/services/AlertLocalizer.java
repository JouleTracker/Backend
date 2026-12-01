package com.jouletracker.platform.alerts.domain.services;

import com.jouletracker.platform.alerts.domain.model.aggregates.Alert;
import com.jouletracker.platform.alerts.domain.model.valueobjects.AlertSeverity;
import com.jouletracker.platform.alerts.domain.model.valueobjects.AlertStatus;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Localizes system-generated alert titles, descriptions, severity labels, statuses,
 * and recommended actions. Defaults to Spanish ({@code es}) and supports English
 * when explicitly requested via {@code Accept-Language: en}.
 */
public final class AlertLocalizer {

    public static final Locale DEFAULT_LOCALE = Locale.forLanguageTag("es");

    private static final Pattern EN_DAILY_CONSUMED_PATTERN = Pattern.compile(
            "^Device (.+) consumed ([0-9.,]+) kWh today \\(recommended limit: ([0-9.,]+) kWh/day\\)\\.?$"
    );
    private static final Pattern ES_DAILY_CONSUMED_PATTERN = Pattern.compile(
            "^El equipo (.+) consumió ([0-9.,]+) kWh hoy \\(límite recomendado: ([0-9.,]+) kWh/día\\)\\.?$"
    );
    private static final Pattern EN_PREVENTIVE_PATTERN = Pattern.compile(
            "^Device (.+) reached ([0-9.,]+) kWh of ([0-9.,]+) kWh recommended daily\\.?$"
    );
    private static final Pattern ES_PREVENTIVE_PATTERN = Pattern.compile(
            "^El equipo (.+) alcanzó ([0-9.,]+) kWh de ([0-9.,]+) kWh diarios recomendados\\.?$"
    );
    private static final Pattern EN_POWER_EXCESS_PATTERN = Pattern.compile(
            "^Instantaneous power of ([0-9.,]+) kW exceeds the configured limit of ([0-9.,]+) kW\\.?$"
    );
    private static final Pattern ES_POWER_EXCESS_PATTERN = Pattern.compile(
            "^La potencia instantánea de ([0-9.,]+) kW supera el límite configurado de ([0-9.,]+) kW\\.?$"
    );

    private AlertLocalizer() {
    }

    public static Locale resolveLocale(@Nullable String acceptLanguageHeader) {
        if (acceptLanguageHeader == null || acceptLanguageHeader.isBlank()) {
            return DEFAULT_LOCALE;
        }
        String primary = acceptLanguageHeader.split(",")[0].trim();
        int semicolonIndex = primary.indexOf(';');
        if (semicolonIndex >= 0) {
            primary = primary.substring(0, semicolonIndex).trim();
        }
        if (primary.isEmpty()) {
            return DEFAULT_LOCALE;
        }
        Locale parsed = Locale.forLanguageTag(primary);
        if ("en".equalsIgnoreCase(parsed.getLanguage())) {
            return Locale.ENGLISH;
        }
        return DEFAULT_LOCALE;
    }

    public static boolean isEnglish(@Nullable Locale locale) {
        return locale != null && "en".equalsIgnoreCase(locale.getLanguage());
    }

    public static String dailyLimitCriticalTitle(String sensorDisplayName) {
        return "Límite diario excedido (crítico): " + sensorDisplayName;
    }

    public static String dailyLimitWarningTitle(String sensorDisplayName) {
        return "Límite diario excedido: " + sensorDisplayName;
    }

    public static String dailyLimitDescription(String deviceDisplayName, double todayKwh, double dailyLimit) {
        return String.format(
                Locale.US,
                "El equipo %s consumió %.2f kWh hoy (límite recomendado: %.2f kWh/día).",
                deviceDisplayName,
                todayKwh,
                dailyLimit
        );
    }

    public static String preventiveWarningTitle(String sensorDisplayName) {
        return "Aviso preventivo de consumo: " + sensorDisplayName;
    }

    public static String preventiveWarningDescription(String deviceDisplayName, double todayKwh, double dailyLimit) {
        return String.format(
                Locale.US,
                "El equipo %s alcanzó %.2f kWh de %.2f kWh diarios recomendados.",
                deviceDisplayName,
                todayKwh,
                dailyLimit
        );
    }

    public static String powerExcessTitle(String deviceDisplayName) {
        return "Exceso de potencia detectado: " + deviceDisplayName;
    }

    public static String powerExcessDescription(double effectivePowerKw, double powerLimitKw) {
        return String.format(
                Locale.US,
                "La potencia instantánea de %.2f kW supera el límite configurado de %.2f kW.",
                effectivePowerKw,
                powerLimitKw
        );
    }

    public static String localizeTitle(@Nullable String title, @Nullable Locale locale) {
        if (title == null || title.isBlank()) {
            return "";
        }
        if (isEnglish(locale)) {
            if (title.startsWith("Límite diario excedido (crítico): ")) {
                return "Daily limit exceeded (critical): " + title.substring("Límite diario excedido (crítico): ".length());
            }
            if (title.startsWith("Límite diario excedido: ")) {
                return "Daily limit exceeded: " + title.substring("Límite diario excedido: ".length());
            }
            if (title.startsWith("Límite diario superado: ")) {
                return "Daily limit exceeded: " + title.substring("Límite diario superado: ".length());
            }
            if (title.startsWith("Aviso preventivo de consumo: ")) {
                return "Preventive consumption warning: " + title.substring("Aviso preventivo de consumo: ".length());
            }
            if (title.startsWith("Exceso de potencia detectado: ")) {
                return "Power excess detected: " + title.substring("Exceso de potencia detectado: ".length());
            }
            if (title.startsWith("Límite mensual de consumo alcanzado: ")) {
                return "Monthly consumption limit reached: " + title.substring("Límite mensual de consumo alcanzado: ".length());
            }
            return title;
        }

        if (title.startsWith("Daily limit exceeded (critical): ")) {
            return "Límite diario excedido (crítico): " + title.substring("Daily limit exceeded (critical): ".length());
        }
        if (title.startsWith("Daily limit exceeded: ")) {
            return "Límite diario excedido: " + title.substring("Daily limit exceeded: ".length());
        }
        if (title.startsWith("Preventive consumption warning: ")) {
            return "Aviso preventivo de consumo: " + title.substring("Preventive consumption warning: ".length());
        }
        if (title.startsWith("Power excess detected: ")) {
            return "Exceso de potencia detectado: " + title.substring("Power excess detected: ".length());
        }
        return title;
    }

    public static String localizeDescription(@Nullable String description, @Nullable Locale locale) {
        if (description == null || description.isBlank()) {
            return "";
        }
        if (isEnglish(locale)) {
            Matcher dailyMatcher = ES_DAILY_CONSUMED_PATTERN.matcher(description);
            if (dailyMatcher.matches()) {
                return String.format(
                        "Device %s consumed %s kWh today (recommended limit: %s kWh/day).",
                        dailyMatcher.group(1),
                        dailyMatcher.group(2),
                        dailyMatcher.group(3)
                );
            }
            Matcher preventiveMatcher = ES_PREVENTIVE_PATTERN.matcher(description);
            if (preventiveMatcher.matches()) {
                return String.format(
                        "Device %s reached %s kWh of %s kWh recommended daily.",
                        preventiveMatcher.group(1),
                        preventiveMatcher.group(2),
                        preventiveMatcher.group(3)
                );
            }
            Matcher powerMatcher = ES_POWER_EXCESS_PATTERN.matcher(description);
            if (powerMatcher.matches()) {
                return String.format(
                        "Instantaneous power of %s kW exceeds the configured limit of %s kW.",
                        powerMatcher.group(1),
                        powerMatcher.group(2)
                );
            }
            return description;
        }

        Matcher dailyMatcher = EN_DAILY_CONSUMED_PATTERN.matcher(description);
        if (dailyMatcher.matches()) {
            return String.format(
                    "El equipo %s consumió %s kWh hoy (límite recomendado: %s kWh/día).",
                    dailyMatcher.group(1),
                    dailyMatcher.group(2),
                    dailyMatcher.group(3)
            );
        }
        Matcher preventiveMatcher = EN_PREVENTIVE_PATTERN.matcher(description);
        if (preventiveMatcher.matches()) {
            return String.format(
                    "El equipo %s alcanzó %s kWh de %s kWh diarios recomendados.",
                    preventiveMatcher.group(1),
                    preventiveMatcher.group(2),
                    preventiveMatcher.group(3)
            );
        }
        Matcher powerMatcher = EN_POWER_EXCESS_PATTERN.matcher(description);
        if (powerMatcher.matches()) {
            return String.format(
                    "La potencia instantánea de %s kW supera el límite configurado de %s kW.",
                    powerMatcher.group(1),
                    powerMatcher.group(2)
            );
        }
        return description;
    }

    public static String localizeSeverityLabel(@Nullable AlertSeverity severity, @Nullable Locale locale) {
        AlertSeverity resolved = severity != null ? severity : AlertSeverity.WARNING;
        if (isEnglish(locale)) {
            return switch (resolved) {
                case CRITICAL -> "Critical";
                case WARNING -> "Warning";
                case INFO -> "Info";
            };
        }
        return switch (resolved) {
            case CRITICAL -> "Crítica";
            case WARNING -> "Advertencia";
            case INFO -> "Informativa";
        };
    }

    public static String localizeStatus(@Nullable AlertStatus status, @Nullable Locale locale) {
        AlertStatus resolved = status != null ? status : AlertStatus.ACTIVE;
        if (isEnglish(locale)) {
            return resolved == AlertStatus.READ ? "Read" : "Active";
        }
        return resolved.getDisplayName();
    }

    public static String localizeRecommendedAction(Alert alert, @Nullable Locale locale) {
        AlertSeverity severity = alert.getSeverity() != null ? alert.getSeverity() : AlertSeverity.WARNING;
        String lowerTitle = alert.getTitle() != null ? alert.getTitle().toLowerCase(Locale.ROOT) : "";
        boolean isPowerAlert = lowerTitle.contains("potencia") || lowerTitle.contains("power");
        boolean isMonthlyAlert = lowerTitle.contains("mensual") || lowerTitle.contains("monthly");

        if (isEnglish(locale)) {
            if (severity == AlertSeverity.CRITICAL) {
                return isPowerAlert
                        ? "Reduce the device load immediately and review its power threshold in Devices."
                        : "Inspect the appliance operating schedule and apply energy-saving actions to avoid excess charges.";
            }
            if (severity == AlertSeverity.WARNING) {
                return isMonthlyAlert
                        ? "Review your monthly threshold and prioritize reducing consumption on high-demand appliances."
                        : "Monitor this device's usage today and schedule off-hours shutdowns.";
            }
            return "Check your energy dashboard to stay on track with your consumption targets.";
        }

        if (severity == AlertSeverity.CRITICAL) {
            return isPowerAlert
                    ? "Reduce de inmediato la carga del equipo y verifica su límite de potencia en Dispositivos."
                    : "Revisa el horario de operación del equipo y aplica medidas de ahorro para evitar sobrecostos.";
        }
        if (severity == AlertSeverity.WARNING) {
            return isMonthlyAlert
                    ? "Revisa tu límite mensual en Configuración y prioriza reducir el uso de los equipos de mayor demanda."
                    : "Monitorea el consumo de este equipo hoy y programa su apagado fuera de horario.";
        }
        return "Consulta tu panel de consumo para mantener tus metas energéticas al día.";
    }

    public static String formatTimeAgo(LocalDateTime createdAt, @Nullable Locale locale) {
        long minutes = Math.max(0, Duration.between(createdAt, LocalDateTime.now()).toMinutes());
        if (isEnglish(locale)) {
            if (minutes < 1) {
                return "Just now";
            }
            if (minutes < 60) {
                return minutes + " min ago";
            }
            long hours = minutes / 60;
            if (hours < 24) {
                return hours + " h ago";
            }
            long days = hours / 24;
            return days + " d ago";
        }

        if (minutes < 1) {
            return "Ahora";
        }
        if (minutes < 60) {
            return "Hace " + minutes + " min";
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return "Hace " + hours + " h";
        }
        long days = hours / 24;
        return "Hace " + days + " d";
    }
}
