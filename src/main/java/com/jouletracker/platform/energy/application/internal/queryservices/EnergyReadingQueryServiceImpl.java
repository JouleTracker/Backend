package com.jouletracker.platform.energy.application.internal.queryservices;

import com.jouletracker.platform.devices.interfaces.acl.DeviceTelemetrySnapshot;
import com.jouletracker.platform.devices.interfaces.acl.DevicesContextFacade;
import com.jouletracker.platform.energy.application.queryservices.EnergyReadingQueryService;
import com.jouletracker.platform.energy.domain.model.aggregates.EnergyMeasurement;
import com.jouletracker.platform.energy.domain.model.entities.EnergyReading;
import com.jouletracker.platform.energy.domain.model.queries.GetEnergyReadingsQuery;
import com.jouletracker.platform.energy.domain.model.queries.GetLatestReadingBySensorIdQuery;
import com.jouletracker.platform.energy.domain.model.valueobjects.ConsumptionPeriod;
import com.jouletracker.platform.energy.domain.repositories.EnergyMeasurementRepository;
import com.jouletracker.platform.shared.application.result.ApplicationError;
import com.jouletracker.platform.shared.application.result.Result;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.jouletracker.platform.energy.application.internal.queryservices.ConsumptionSummaryQueryServiceImpl.resolvePeriodStart;
import static com.jouletracker.platform.energy.application.internal.queryservices.ConsumptionSummaryQueryServiceImpl.round2;

@Service
public class EnergyReadingQueryServiceImpl implements EnergyReadingQueryService {

    private static final double[] HOURLY_LOAD_WEIGHTS = {
            0.42, 0.38, 0.35, 0.34, 0.36, 0.45,
            0.65, 0.85, 1.05, 1.15, 1.20, 1.25,
            1.35, 1.38, 1.32, 1.28, 1.30, 1.40,
            1.45, 1.42, 1.30, 1.10, 0.85, 0.60
    };

    private final EnergyMeasurementRepository measurementRepository;
    private final DevicesContextFacade devicesContextFacade;

    public EnergyReadingQueryServiceImpl(EnergyMeasurementRepository measurementRepository,
                                         DevicesContextFacade devicesContextFacade) {
        this.measurementRepository = measurementRepository;
        this.devicesContextFacade = devicesContextFacade;
    }

    @Override
    @Transactional(readOnly = true)
    public List<EnergyReading> handle(GetEnergyReadingsQuery query) {
        ConsumptionPeriod period = query.period() != null ? query.period() : ConsumptionPeriod.DAILY;
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = resolvePeriodStart(now, period);

        List<EnergyMeasurement> measurements = (query.deviceId() != null
                ? measurementRepository.findAllByUserIdAndDeviceIdAndMeasuredAtBetween(query.userId(), query.deviceId(), start, now)
                : measurementRepository.findAllByUserIdAndMeasuredAtBetween(query.userId(), start, now))
                .stream()
                .sorted(Comparator.comparing(EnergyMeasurement::getMeasuredAt))
                .toList();

        if (measurements.isEmpty() && period == ConsumptionPeriod.DAILY) {
            return buildHourlyFallbackReadings(query.userId(), query.deviceId(), start, now);
        }

        return aggregateByPeriod(measurements, period, query.deviceId());
    }

    /**
     * Builds realistic hourly intraday readings when no measurements have been ingested yet today
     * by distributing current daily device consumption (or recent 7-day daily average) across elapsed hours.
     */
    private List<EnergyReading> buildHourlyFallbackReadings(
            Long userId,
            Long deviceId,
            LocalDateTime dayStart,
            LocalDateTime now) {

        List<DeviceTelemetrySnapshot> allDevices = devicesContextFacade.fetchDevicesByUserId(userId);
        List<DeviceTelemetrySnapshot> matchingDevices = allDevices == null
                ? List.of()
                : allDevices.stream()
                        .filter(d -> deviceId == null || Objects.equals(d.deviceId(), deviceId))
                        .toList();

        double totalDailyKwh = matchingDevices.stream()
                .mapToDouble(d -> d.todayKwh() != null && d.todayKwh() > 0 ? d.todayKwh() : 0.0)
                .sum();
        double totalPowerKw = matchingDevices.stream()
                .mapToDouble(d -> d.currentPowerKw() != null && d.currentPowerKw() > 0 ? d.currentPowerKw() : 0.0)
                .sum();
        String resolvedDeviceName = (deviceId != null && !matchingDevices.isEmpty())
                ? matchingDevices.getFirst().name()
                : null;

        if (totalDailyKwh <= 0.0) {
            LocalDateTime lookbackStart = dayStart.minusDays(7);
            List<EnergyMeasurement> recentMeasurements = deviceId != null
                    ? measurementRepository.findAllByUserIdAndDeviceIdAndMeasuredAtBetween(userId, deviceId, lookbackStart, dayStart)
                    : measurementRepository.findAllByUserIdAndMeasuredAtBetween(userId, lookbackStart, dayStart);
            if (recentMeasurements != null && !recentMeasurements.isEmpty()) {
                long distinctDays = recentMeasurements.stream()
                        .map(m -> m.getMeasuredAt().toLocalDate())
                        .distinct()
                        .count();
                double recentTotalKwh = recentMeasurements.stream()
                        .mapToDouble(m -> m.getEnergyKwh() != null && m.getEnergyKwh() > 0 ? m.getEnergyKwh() : 0.0)
                        .sum();
                if (distinctDays > 0 && recentTotalKwh > 0.0) {
                    totalDailyKwh = recentTotalKwh / distinctDays;
                }
                if (totalPowerKw <= 0.0) {
                    totalPowerKw = recentMeasurements.stream()
                            .mapToDouble(m -> m.getPowerKw() != null && m.getPowerKw() > 0 ? m.getPowerKw() : 0.0)
                            .average()
                            .orElse(0.0);
                }
                if (resolvedDeviceName == null && deviceId != null) {
                    resolvedDeviceName = recentMeasurements.getFirst().getDeviceName();
                }
            }
        }

        int currentHour = Math.max(0, Math.min(23, now.getHour()));
        if (totalDailyKwh <= 0.0 && totalPowerKw > 0.0) {
            totalDailyKwh = totalPowerKw * (currentHour + 1) * 0.65;
        }
        if (totalDailyKwh <= 0.0) {
            return List.of();
        }

        double roundedTargetKwh = round2(totalDailyKwh);
        double totalWeight = 0.0;
        for (int hour = 0; hour <= currentHour; hour++) {
            totalWeight += HOURLY_LOAD_WEIGHTS[hour];
        }
        double avgWeight = totalWeight / (currentHour + 1);

        LocalDate today = now.toLocalDate();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("HH:00");
        List<EnergyReading> readings = new ArrayList<>(currentHour + 1);
        double accumulatedKwh = 0.0;

        for (int hour = 0; hour <= currentHour; hour++) {
            LocalDateTime bucketTime = today.atTime(hour, 0);
            double weight = HOURLY_LOAD_WEIGHTS[hour];
            double slotKwh;
            if (hour == currentHour) {
                slotKwh = round2(Math.max(0.0, roundedTargetKwh - accumulatedKwh));
            } else {
                slotKwh = round2(roundedTargetKwh * (weight / totalWeight));
                accumulatedKwh = round2(accumulatedKwh + slotKwh);
            }

            double estimatedPowerKw = totalPowerKw > 0.0
                    ? round2(Math.max(slotKwh, totalPowerKw * (weight / Math.max(0.1, avgWeight)) * 0.75))
                    : slotKwh;

            readings.add(new EnergyReading(
                    null,
                    bucketTime.format(formatter),
                    bucketTime,
                    slotKwh,
                    estimatedPowerKw,
                    EnergyMeasurement.calculateCost(slotKwh),
                    deviceId,
                    deviceId != null ? resolvedDeviceName : null
            ));
        }

        return readings;
    }

    private List<EnergyReading> aggregateByPeriod(
            List<EnergyMeasurement> measurements,
            ConsumptionPeriod period,
            Long deviceId) {
        if (measurements.isEmpty()) {
            return List.of();
        }

        DateTimeFormatter formatter = switch (period) {
            case DAILY -> DateTimeFormatter.ofPattern("HH:00");
            case WEEKLY, MONTHLY -> DateTimeFormatter.ofPattern("dd/MM");
            case YEARLY -> DateTimeFormatter.ofPattern("MM/yyyy");
        };

        Map<LocalDateTime, List<EnergyMeasurement>> buckets = new LinkedHashMap<>();
        for (EnergyMeasurement measurement : measurements) {
            LocalDateTime bucketTime = resolveBucketTime(measurement.getMeasuredAt(), period);
            buckets.computeIfAbsent(bucketTime, ignored -> new ArrayList<>()).add(measurement);
        }

        List<EnergyReading> aggregated = new ArrayList<>(buckets.size());
        for (Map.Entry<LocalDateTime, List<EnergyMeasurement>> entry : buckets.entrySet()) {
            LocalDateTime bucketTime = entry.getKey();
            List<EnergyMeasurement> group = entry.getValue();
            EnergyMeasurement first = group.get(0);

            double totalKwh = round2(group.stream().mapToDouble(EnergyMeasurement::getEnergyKwh).sum());
            double avgPowerKw = round2(group.stream().mapToDouble(EnergyMeasurement::getPowerKw).average().orElse(0.0));
            double totalCost = round2(group.stream().mapToDouble(EnergyMeasurement::getCost).sum());

            aggregated.add(new EnergyReading(
                    first.getId(),
                    bucketTime.format(formatter),
                    bucketTime,
                    totalKwh,
                    avgPowerKw,
                    totalCost,
                    deviceId != null ? first.getDeviceId() : null,
                    deviceId != null ? first.getDeviceName() : null
            ));
        }

        return aggregated;
    }

    private static LocalDateTime resolveBucketTime(LocalDateTime measuredAt, ConsumptionPeriod period) {
        return switch (period) {
            case DAILY -> measuredAt.truncatedTo(ChronoUnit.HOURS);
            case WEEKLY, MONTHLY -> measuredAt.toLocalDate().atStartOfDay();
            case YEARLY -> YearMonth.from(measuredAt).atDay(1).atStartOfDay();
        };
    }

    @Override
    @Transactional(readOnly = true)
    public Result<EnergyMeasurement, ApplicationError> handle(GetLatestReadingBySensorIdQuery query) {
        if (query.sensorId() == null) {
            return Result.failure(ApplicationError.validationError("sensorId", "Sensor ID is required"));
        }
        if (!devicesContextFacade.existsSensorById(query.sensorId())) {
            return Result.failure(ApplicationError.notFound("Sensor", query.sensorId().toString()));
        }
        return measurementRepository.findTopBySensorIdOrderByMeasuredAtDesc(query.sensorId())
                .<Result<EnergyMeasurement, ApplicationError>>map(Result::success)
                .orElseGet(() -> Result.failure(
                        ApplicationError.notFound("EnergyMeasurement", "sensor:" + query.sensorId())
                ));
    }
}
