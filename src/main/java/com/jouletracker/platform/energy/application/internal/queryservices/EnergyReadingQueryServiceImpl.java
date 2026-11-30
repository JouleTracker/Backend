package com.jouletracker.platform.energy.application.internal.queryservices;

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

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.jouletracker.platform.energy.application.internal.queryservices.ConsumptionSummaryQueryServiceImpl.resolvePeriodStart;
import static com.jouletracker.platform.energy.application.internal.queryservices.ConsumptionSummaryQueryServiceImpl.round2;

@Service
public class EnergyReadingQueryServiceImpl implements EnergyReadingQueryService {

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

        return aggregateByPeriod(measurements, period, query.deviceId());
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
