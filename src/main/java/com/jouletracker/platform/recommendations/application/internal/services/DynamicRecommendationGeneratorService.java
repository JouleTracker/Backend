package com.jouletracker.platform.recommendations.application.internal.services;

import com.jouletracker.platform.devices.interfaces.acl.DeviceTelemetrySnapshot;
import com.jouletracker.platform.devices.interfaces.acl.DevicesContextFacade;
import com.jouletracker.platform.devices.interfaces.acl.SensorThresholdSnapshot;
import com.jouletracker.platform.energy.interfaces.acl.EnergyContextFacade;
import com.jouletracker.platform.recommendations.domain.model.aggregates.Recommendation;
import com.jouletracker.platform.recommendations.domain.repositories.RecommendationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Dynamically evaluates a user's registered devices, appliance categories, and consumption
 * telemetry to generate actionable Spanish energy-saving recommendations.
 */
@Service
public class DynamicRecommendationGeneratorService {

    private static final double DEFAULT_TARIFF_PEN_PER_KWH = 0.70;
    private static final int MAX_RECOMMENDATIONS_PER_USER = 6;
    private static final int MAX_TITLE_LENGTH = 180;
    private static final int MAX_CATEGORY_LENGTH = 30;

    private final RecommendationRepository recommendationRepository;
    private final DevicesContextFacade devicesContextFacade;
    private final EnergyContextFacade energyContextFacade;

    public DynamicRecommendationGeneratorService(
            RecommendationRepository recommendationRepository,
            DevicesContextFacade devicesContextFacade,
            EnergyContextFacade energyContextFacade) {
        this.recommendationRepository = recommendationRepository;
        this.devicesContextFacade = devicesContextFacade;
        this.energyContextFacade = energyContextFacade;
    }

    @Transactional
    public List<Recommendation> generateMissingRecommendations(
            Long userId,
            List<Recommendation> existingRecommendations) {

        if (userId == null || userId <= 0) {
            return List.of();
        }

        List<DeviceTelemetrySnapshot> devices = devicesContextFacade.fetchDevicesByUserId(userId);
        if (devices == null || devices.isEmpty()) {
            return List.of();
        }

        List<Recommendation> existing = existingRecommendations != null ? existingRecommendations : List.of();
        if (existing.size() >= MAX_RECOMMENDATIONS_PER_USER) {
            return List.of();
        }

        Map<Long, SensorThresholdSnapshot> sensorByDeviceId = new HashMap<>();
        List<SensorThresholdSnapshot> sensors = devicesContextFacade.fetchSensorThresholdsByUserId(userId);
        if (sensors != null) {
            for (SensorThresholdSnapshot sensor : sensors) {
                if (sensor.assignedDeviceId() != null) {
                    sensorByDeviceId.putIfAbsent(sensor.assignedDeviceId(), sensor);
                }
            }
        }

        Map<Long, Double> recent30dConsumption = energyContextFacade.fetchRecentDeviceConsumptionKwh(userId, 30);

        Set<String> existingNormalizedTitles = new HashSet<>();
        for (Recommendation rec : existing) {
            if (rec.getTitle() != null) {
                existingNormalizedTitles.add(normalize(rec.getTitle()));
            }
        }

        List<DeviceEvaluation> evaluations = devices.stream()
                .map(device -> evaluateDevice(device, sensorByDeviceId.get(device.deviceId()), recent30dConsumption))
                .sorted(Comparator.comparingDouble(DeviceEvaluation::estimatedMonthlyKwh).reversed())
                .toList();

        List<Recommendation> created = new ArrayList<>();
        int remainingSlots = MAX_RECOMMENDATIONS_PER_USER - existing.size();

        for (DeviceEvaluation evaluation : evaluations) {
            if (remainingSlots <= 0) {
                break;
            }
            String deviceNameNorm = normalize(evaluation.device().name());
            boolean alreadyCovered = existingNormalizedTitles.stream()
                    .anyMatch(title -> !deviceNameNorm.isBlank() && title.contains(deviceNameNorm));
            if (alreadyCovered) {
                continue;
            }

            Recommendation candidate = buildRecommendation(userId, evaluation);
            String candidateTitleNorm = normalize(candidate.getTitle());
            if (existingNormalizedTitles.contains(candidateTitleNorm)) {
                continue;
            }

            Recommendation saved = recommendationRepository.save(candidate);
            created.add(saved);
            existingNormalizedTitles.add(candidateTitleNorm);
            remainingSlots--;
        }

        return created;
    }

    private DeviceEvaluation evaluateDevice(
            DeviceTelemetrySnapshot device,
            SensorThresholdSnapshot sensor,
            Map<Long, Double> recent30dConsumption) {

        ApplianceBucket bucket = classifyAppliance(device.category(), device.name());
        double dailyKwh = device.todayKwh() != null && device.todayKwh() > 0 ? device.todayKwh() : 0.0;
        double currentPowerKw = device.currentPowerKw() != null && device.currentPowerKw() > 0 ? device.currentPowerKw() : 0.0;
        double measured30d = device.deviceId() != null
                ? recent30dConsumption.getOrDefault(device.deviceId(), 0.0)
                : 0.0;

        double estimatedMonthlyKwh = Math.max(measured30d, dailyKwh * 30.0);
        if (estimatedMonthlyKwh <= 0.0) {
            if (currentPowerKw > 0.0) {
                estimatedMonthlyKwh = currentPowerKw * bucket.defaultDailyHours * 30.0;
            } else {
                estimatedMonthlyKwh = bucket.baselineMonthlyKwh;
            }
        }

        boolean powerExceeded = device.powerLimitKw() != null
                && device.powerLimitKw() > 0
                && currentPowerKw > device.powerLimitKw();

        Double recommendedDailyKwh = sensor != null ? sensor.recommendedDailyKwh() : null;
        boolean dailyLimitExceeded = recommendedDailyKwh != null
                && recommendedDailyKwh > 0
                && dailyKwh > recommendedDailyKwh;

        return new DeviceEvaluation(
                device,
                bucket,
                round2(estimatedMonthlyKwh),
                round2(dailyKwh),
                round2(currentPowerKw),
                recommendedDailyKwh,
                powerExceeded,
                dailyLimitExceeded
        );
    }

    private Recommendation buildRecommendation(Long userId, DeviceEvaluation evaluation) {
        DeviceTelemetrySnapshot device = evaluation.device();
        ApplianceBucket bucket = evaluation.bucket();
        String deviceName = device.name() != null && !device.name().isBlank() ? device.name().trim() : "Equipo";
        String locationSuffix = (device.location() != null && !device.location().isBlank())
                ? " en " + device.location().trim()
                : "";

        double savingRate = (evaluation.powerExceeded() || evaluation.dailyLimitExceeded())
                ? Math.min(0.28, bucket.savingRate + 0.05)
                : bucket.savingRate;

        double estimatedSavingKwh = round2(Math.max(bucket.minMonthlySavingKwh, evaluation.estimatedMonthlyKwh() * savingRate));
        double estimatedSavingAmount = round2(estimatedSavingKwh * DEFAULT_TARIFF_PEN_PER_KWH);

        String alertContext = buildAlertContext(evaluation);

        String title;
        String description;
        String categoryLabel;

        switch (bucket) {
            case HVAC -> {
                title = truncate("Optimiza la climatización de " + deviceName, MAX_TITLE_LENGTH);
                description = String.format(
                        Locale.US,
                        "%sAjusta %s%s a 24 °C, limpia sus filtros cada mes y programa el apagado automático fuera del horario de atención para reducir hasta %.1f kWh/mes (ahorro estimado de S/ %.2f/mes).",
                        alertContext,
                        deviceName,
                        locationSuffix,
                        estimatedSavingKwh,
                        estimatedSavingAmount
                );
                categoryLabel = "Climatización";
            }
            case REFRIGERATION -> {
                title = truncate("Mejora la eficiencia térmica de " + deviceName, MAX_TITLE_LENGTH);
                description = String.format(
                        Locale.US,
                        "%sRevisa los burletes y limpia el condensador de %s%s, mantén la temperatura en rango óptimo y evita aperturas prolongadas para ahorrar cerca de %.1f kWh/mes (S/ %.2f/mes).",
                        alertContext,
                        deviceName,
                        locationSuffix,
                        estimatedSavingKwh,
                        estimatedSavingAmount
                );
                categoryLabel = "Refrigeración";
            }
            case LIGHTING -> {
                title = truncate("Optimiza la iluminación en " + deviceName, MAX_TITLE_LENGTH);
                description = String.format(
                        Locale.US,
                        "%sUtiliza luminarias LED de alta eficiencia, aprovecha la luz natural y agrega temporizadores o sensores de presencia en %s%s para ahorrar aproximadamente %.1f kWh/mes (S/ %.2f/mes).",
                        alertContext,
                        deviceName,
                        locationSuffix,
                        estimatedSavingKwh,
                        estimatedSavingAmount
                );
                categoryLabel = "Iluminación";
            }
            case OFFICE_POS -> {
                title = truncate("Reduce el consumo en espera de " + deviceName, MAX_TITLE_LENGTH);
                description = String.format(
                        Locale.US,
                        "%sConfigura suspensión automática en %s%s y desconecta periféricos con regletas inteligentes al cierre de jornada para eliminar cargas fantasma y ahorrar %.1f kWh/mes (S/ %.2f/mes).",
                        alertContext,
                        deviceName,
                        locationSuffix,
                        estimatedSavingKwh,
                        estimatedSavingAmount
                );
                categoryLabel = "Oficina / POS";
            }
            case KITCHEN -> {
                title = truncate("Programa ciclos eficientes para " + deviceName, MAX_TITLE_LENGTH);
                description = String.format(
                        Locale.US,
                        "%sAgrupa los horarios de operación de %s%s, realiza mantenimiento preventivo periódico y evita mantener el equipo encendido en vacío para reducir unos %.1f kWh/mes (S/ %.2f/mes).",
                        alertContext,
                        deviceName,
                        locationSuffix,
                        estimatedSavingKwh,
                        estimatedSavingAmount
                );
                categoryLabel = "Cocina";
            }
            default -> {
                title = truncate("Optimiza el horario de uso de " + deviceName, MAX_TITLE_LENGTH);
                description = String.format(
                        Locale.US,
                        "%sMonitorea los picos de demanda de %s%s y programa su operación fuera de horas punta para ahorrar aproximadamente %.1f kWh/mes (S/ %.2f/mes).",
                        alertContext,
                        deviceName,
                        locationSuffix,
                        estimatedSavingKwh,
                        estimatedSavingAmount
                );
                categoryLabel = resolveCustomCategory(device.category());
            }
        }

        return new Recommendation(
                null,
                userId,
                title,
                description,
                estimatedSavingKwh,
                estimatedSavingAmount,
                truncate(categoryLabel, MAX_CATEGORY_LENGTH),
                false,
                LocalDateTime.now()
        );
    }

    private String buildAlertContext(DeviceEvaluation evaluation) {
        if (evaluation.powerExceeded() && evaluation.device().powerLimitKw() != null) {
            return String.format(
                    Locale.US,
                    "Detectamos una potencia actual de %.2f kW (sobre el límite de %.2f kW). ",
                    evaluation.currentPowerKw(),
                    evaluation.device().powerLimitKw()
            );
        }
        if (evaluation.dailyLimitExceeded() && evaluation.recommendedDailyKwh() != null) {
            return String.format(
                    Locale.US,
                    "Hoy acumula %.2f kWh frente al límite sugerido de %.2f kWh/día. ",
                    evaluation.dailyKwh(),
                    evaluation.recommendedDailyKwh()
            );
        }
        return "";
    }

    private ApplianceBucket classifyAppliance(String category, String name) {
        String normalizedCategory = normalize(category);
        ApplianceBucket fromCategory = matchSpecificBucket(normalizedCategory);
        if (fromCategory != null) {
            return fromCategory;
        }

        String normalizedName = normalize(name);
        ApplianceBucket fromName = matchSpecificBucket(normalizedName);
        if (fromName != null) {
            return fromName;
        }

        if (containsAny(normalizedCategory + " " + normalizedName, "electrodom")) {
            return ApplianceBucket.KITCHEN;
        }
        return ApplianceBucket.GENERAL;
    }

    private ApplianceBucket matchSpecificBucket(String text) {
        if (text.isBlank()) {
            return null;
        }
        if (containsAny(text, "climat", "hvac", "aire acondicionado", "a/c", "ventil", "minisplit")) {
            return ApplianceBucket.HVAC;
        }
        if (containsAny(text, "refrig", "congel", "vitrina", "nevera", "frigor", "cooler", "freezer", "heladera")) {
            return ApplianceBucket.REFRIGERATION;
        }
        if (containsAny(text, "ilumin", "luz", "luces", "lampara", "foco", "led", "light")) {
            return ApplianceBucket.LIGHTING;
        }
        if (containsAny(text, "oficina", "pos", "comput", "servidor", "terminal", "caja", "laptop", "pc", "televisor", "smart tv", "entreten", "standby")) {
            return ApplianceBucket.OFFICE_POS;
        }
        if (containsAny(text, "cocina", "horno", "terma", "calefac", "calentador", "cafetera", "microondas", "hervidor", "lavadora", "secadora")) {
            return ApplianceBucket.KITCHEN;
        }
        return null;
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String needle : needles) {
            if (haystack.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static String normalize(String input) {
        if (input == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    private static String resolveCustomCategory(String category) {
        if (category == null || category.isBlank()) {
            return "Eficiencia";
        }
        return category.trim();
    }

    private static String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) {
            return value;
        }
        return value.substring(0, maxLen);
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private enum ApplianceBucket {
        HVAC(0.18, 18.0, 8.0, 160.0),
        REFRIGERATION(0.14, 14.0, 18.0, 140.0),
        LIGHTING(0.25, 8.0, 10.0, 45.0),
        OFFICE_POS(0.15, 7.0, 10.0, 55.0),
        KITCHEN(0.16, 10.0, 4.0, 95.0),
        GENERAL(0.12, 8.0, 6.0, 60.0);

        final double savingRate;
        final double minMonthlySavingKwh;
        final double defaultDailyHours;
        final double baselineMonthlyKwh;

        ApplianceBucket(double savingRate, double minMonthlySavingKwh, double defaultDailyHours, double baselineMonthlyKwh) {
            this.savingRate = savingRate;
            this.minMonthlySavingKwh = minMonthlySavingKwh;
            this.defaultDailyHours = defaultDailyHours;
            this.baselineMonthlyKwh = baselineMonthlyKwh;
        }
    }

    private record DeviceEvaluation(
            DeviceTelemetrySnapshot device,
            ApplianceBucket bucket,
            double estimatedMonthlyKwh,
            double dailyKwh,
            double currentPowerKw,
            Double recommendedDailyKwh,
            boolean powerExceeded,
            boolean dailyLimitExceeded
    ) {
    }
}
