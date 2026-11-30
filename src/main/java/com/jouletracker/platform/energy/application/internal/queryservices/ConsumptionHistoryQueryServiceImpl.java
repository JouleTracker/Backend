package com.jouletracker.platform.energy.application.internal.queryservices;

import com.jouletracker.platform.energy.application.queryservices.ConsumptionHistoryQueryService;
import com.jouletracker.platform.energy.domain.model.aggregates.EnergyMeasurement;
import com.jouletracker.platform.energy.domain.model.entities.ConsumptionHistory;
import com.jouletracker.platform.energy.domain.model.queries.GetConsumptionHistoryQuery;
import com.jouletracker.platform.energy.domain.model.valueobjects.ConsumptionPeriod;
import com.jouletracker.platform.energy.domain.repositories.EnergyMeasurementRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.jouletracker.platform.energy.application.internal.queryservices.ConsumptionSummaryQueryServiceImpl.resolvePeriodStart;
import static com.jouletracker.platform.energy.application.internal.queryservices.ConsumptionSummaryQueryServiceImpl.round2;

@Service
public class ConsumptionHistoryQueryServiceImpl implements ConsumptionHistoryQueryService {

    private final EnergyMeasurementRepository measurementRepository;

    public ConsumptionHistoryQueryServiceImpl(EnergyMeasurementRepository measurementRepository) {
        this.measurementRepository = measurementRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConsumptionHistory> handle(GetConsumptionHistoryQuery query) {
        ConsumptionPeriod period = query.period() != null ? query.period() : ConsumptionPeriod.MONTHLY;
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime end = query.to() != null ? query.to() : now;
        LocalDateTime start = query.from() != null ? query.from() : resolvePeriodStart(end, period);
        if (start.isAfter(end)) {
            LocalDateTime tmp = start;
            start = end;
            end = tmp;
        }

        List<EnergyMeasurement> measurements = query.deviceId() != null
                ? measurementRepository.findAllByUserIdAndDeviceIdAndMeasuredAtBetween(query.userId(), query.deviceId(), start, end)
                : measurementRepository.findAllByUserIdAndMeasuredAtBetween(query.userId(), start, end);

        Map<LocalDate, List<EnergyMeasurement>> groupedByDay = measurements.stream()
                .sorted(Comparator.comparing(EnergyMeasurement::getMeasuredAt).reversed())
                .collect(Collectors.groupingBy(
                        m -> m.getMeasuredAt().toLocalDate(),
                        LinkedHashMap::new,
                        Collectors.toList()
                ));

        return groupedByDay.values().stream()
                .map(dayGroup -> {
                    EnergyMeasurement latest = dayGroup.get(0);
                    double totalKwh = round2(dayGroup.stream().mapToDouble(EnergyMeasurement::getEnergyKwh).sum());
                    double totalCost = round2(dayGroup.stream().mapToDouble(EnergyMeasurement::getCost).sum());
                    double peakPowerKw = round2(dayGroup.stream().mapToDouble(EnergyMeasurement::getPowerKw).max().orElse(0.0));
                    boolean singleDevice = query.deviceId() != null
                            || dayGroup.stream().map(EnergyMeasurement::getDeviceId).distinct().count() == 1;

                    return new ConsumptionHistory(
                            latest.getId(),
                            singleDevice ? latest.getDeviceId() : null,
                            singleDevice ? latest.getDeviceName() : null,
                            singleDevice ? latest.getDeviceCategory() : null,
                            peakPowerKw,
                            totalKwh,
                            totalCost,
                            classifyStatus(peakPowerKw),
                            latest.getMeasuredAt()
                    );
                })
                .toList();
    }

    private String classifyStatus(Double powerKw) {
        if (powerKw == null || powerKw <= 0.0) {
            return "Off";
        }
        if (powerKw < 0.05) {
            return "Standby";
        }
        if (powerKw > 2.0) {
            return "High Peak";
        }
        return "Normal";
    }
}