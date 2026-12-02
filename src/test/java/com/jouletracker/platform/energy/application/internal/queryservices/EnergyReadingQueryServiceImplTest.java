package com.jouletracker.platform.energy.application.internal.queryservices;

import com.jouletracker.platform.devices.interfaces.acl.DeviceTelemetrySnapshot;
import com.jouletracker.platform.devices.interfaces.acl.DevicesContextFacade;
import com.jouletracker.platform.energy.domain.model.aggregates.EnergyMeasurement;
import com.jouletracker.platform.energy.domain.model.entities.EnergyReading;
import com.jouletracker.platform.energy.domain.model.queries.GetEnergyReadingsQuery;
import com.jouletracker.platform.energy.domain.model.queries.GetLatestReadingBySensorIdQuery;
import com.jouletracker.platform.energy.domain.model.valueobjects.ConsumptionPeriod;
import com.jouletracker.platform.energy.domain.repositories.EnergyMeasurementRepository;
import com.jouletracker.platform.shared.application.result.ApplicationError;
import com.jouletracker.platform.shared.application.result.Result;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnergyReadingQueryServiceImplTest {

    @Mock
    private EnergyMeasurementRepository measurementRepository;

    @Mock
    private DevicesContextFacade devicesContextFacade;

    @InjectMocks
    private EnergyReadingQueryServiceImpl queryService;

    @Test
    void handleLatestShouldReturnMeasurementWhenSensorAndReadingExist() {
        LocalDateTime measuredAt = LocalDateTime.of(2026, 11, 13, 15, 0, 0);
        EnergyMeasurement latest = new EnergyMeasurement(
                42L, 1L, 10L, 5L, "Refrigeradora", "Electrodomésticos",
                1.2, 0.4, 220.0, 5.45, 0.28, measuredAt
        );
        when(devicesContextFacade.existsSensorById(10L)).thenReturn(true);
        when(measurementRepository.findTopBySensorIdOrderByMeasuredAtDesc(10L)).thenReturn(Optional.of(latest));

        Result<EnergyMeasurement, ApplicationError> result = queryService.handle(new GetLatestReadingBySensorIdQuery(10L));

        assertTrue(result.isSuccess());
        EnergyMeasurement value = ((Result.Success<EnergyMeasurement, ApplicationError>) result).value();
        assertEquals(42L, value.getId());
        assertEquals(10L, value.getSensorId());
        assertEquals(220.0, value.getVoltage());
    }

    @Test
    void handleLatestShouldReturnValidationErrorWhenSensorIdIsNull() {
        Result<EnergyMeasurement, ApplicationError> result = queryService.handle(new GetLatestReadingBySensorIdQuery(null));

        assertTrue(result.isFailure());
        ApplicationError error = ((Result.Failure<EnergyMeasurement, ApplicationError>) result).error();
        assertEquals("VALIDATION_ERROR", error.code());
    }

    @Test
    void handleLatestShouldReturnSensorNotFoundWhenSensorDoesNotExist() {
        when(devicesContextFacade.existsSensorById(77L)).thenReturn(false);

        Result<EnergyMeasurement, ApplicationError> result = queryService.handle(new GetLatestReadingBySensorIdQuery(77L));

        assertTrue(result.isFailure());
        ApplicationError error = ((Result.Failure<EnergyMeasurement, ApplicationError>) result).error();
        assertEquals("SENSOR_NOT_FOUND", error.code());
    }

    @Test
    void handleLatestShouldReturnMeasurementNotFoundWhenSensorHasNoReadings() {
        when(devicesContextFacade.existsSensorById(10L)).thenReturn(true);
        when(measurementRepository.findTopBySensorIdOrderByMeasuredAtDesc(10L)).thenReturn(Optional.empty());

        Result<EnergyMeasurement, ApplicationError> result = queryService.handle(new GetLatestReadingBySensorIdQuery(10L));

        assertTrue(result.isFailure());
        ApplicationError error = ((Result.Failure<EnergyMeasurement, ApplicationError>) result).error();
        assertEquals("ENERGYMEASUREMENT_NOT_FOUND", error.code());
    }

    @Test
    void handleReadingsByDeviceShouldMapFormattedEnergyReadings() {
        LocalDateTime measuredAt = LocalDateTime.of(2026, 11, 13, 9, 15, 0);
        EnergyMeasurement m = new EnergyMeasurement(
                7L, 1L, 10L, 5L, "Laptop", "Cómputo",
                0.09, 0.123, 220.0, 0.41, 0.086, measuredAt
        );
        when(measurementRepository.findAllByUserIdAndDeviceIdAndMeasuredAtBetween(eq(1L), eq(5L), any(), any()))
                .thenReturn(List.of(m));

        List<EnergyReading> readings = queryService.handle(new GetEnergyReadingsQuery(1L, ConsumptionPeriod.DAILY, 5L));

        assertEquals(1, readings.size());
        assertEquals("09:00", readings.get(0).label());
        assertEquals(0.12, readings.get(0).kwh());
        assertEquals(0.09, readings.get(0).cost());
    }

    @Test
    void handleWeeklyReadingsShouldAggregateMultipleMeasurementsPerDayChronologically() {
        LocalDateTime day2Afternoon = LocalDateTime.of(2026, 11, 26, 18, 0, 0);
        LocalDateTime day1Morning = LocalDateTime.of(2026, 11, 25, 8, 0, 0);
        LocalDateTime day2Morning = LocalDateTime.of(2026, 11, 26, 9, 0, 0);

        EnergyMeasurement m1 = new EnergyMeasurement(
                1L, 1L, 10L, 5L, "Refrigeradora", "Electrodomésticos",
                1.0, 1.25, 220.0, 4.5, 0.88, day2Afternoon
        );
        EnergyMeasurement m2 = new EnergyMeasurement(
                2L, 1L, 10L, 5L, "Refrigeradora", "Electrodomésticos",
                0.8, 0.75, 220.0, 3.6, 0.53, day1Morning
        );
        EnergyMeasurement m3 = new EnergyMeasurement(
                3L, 1L, 11L, 6L, "Televisor", "Entretenimiento",
                0.6, 2.10, 220.0, 2.7, 1.47, day2Morning
        );

        when(measurementRepository.findAllByUserIdAndMeasuredAtBetween(eq(1L), any(), any()))
                .thenReturn(List.of(m1, m2, m3));

        List<EnergyReading> readings = queryService.handle(new GetEnergyReadingsQuery(1L, ConsumptionPeriod.WEEKLY, null));

        assertEquals(2, readings.size());
        assertEquals("25/11", readings.get(0).label());
        assertEquals(0.75, readings.get(0).kwh());
        assertEquals("26/11", readings.get(1).label());
        assertEquals(3.35, readings.get(1).kwh());
        assertEquals(2.35, readings.get(1).cost());
    }

    @Test
    void handleYearlyReadingsShouldAggregateMeasurementsByMonth() {
        LocalDateTime nov1 = LocalDateTime.of(2026, 11, 5, 10, 0, 0);
        LocalDateTime nov2 = LocalDateTime.of(2026, 11, 26, 14, 0, 0);
        LocalDateTime oct1 = LocalDateTime.of(2026, 10, 15, 12, 0, 0);

        EnergyMeasurement m1 = new EnergyMeasurement(
                1L, 1L, 10L, 5L, "Refrigeradora", "Electrodomésticos",
                1.0, 5.0, 220.0, 4.5, 3.5, nov1
        );
        EnergyMeasurement m2 = new EnergyMeasurement(
                2L, 1L, 10L, 5L, "Refrigeradora", "Electrodomésticos",
                1.0, 3.5, 220.0, 4.5, 2.45, nov2
        );
        EnergyMeasurement m3 = new EnergyMeasurement(
                3L, 1L, 10L, 5L, "Refrigeradora", "Electrodomésticos",
                1.0, 4.2, 220.0, 4.5, 2.94, oct1
        );

        when(measurementRepository.findAllByUserIdAndMeasuredAtBetween(eq(1L), any(), any()))
                .thenReturn(List.of(m1, m2, m3));

        List<EnergyReading> readings = queryService.handle(new GetEnergyReadingsQuery(1L, ConsumptionPeriod.YEARLY, null));

        assertEquals(2, readings.size());
        assertEquals("10/2026", readings.get(0).label());
        assertEquals(4.2, readings.get(0).kwh());
        assertEquals("11/2026", readings.get(1).label());
        assertEquals(8.5, readings.get(1).kwh());
    }

    @Test
    void handleDailyReadingsShouldInterpolateHourlySeriesFromDeviceConsumptionWhenTodayHasNoMeasurements() {
        when(measurementRepository.findAllByUserIdAndMeasuredAtBetween(eq(2L), any(), any()))
                .thenReturn(List.of());
        when(devicesContextFacade.fetchDevicesByUserId(2L)).thenReturn(List.of(
                new DeviceTelemetrySnapshot(1L, 2L, "Congeladora Comercial", "Cocina Industrial", "Refrigeración", true, 0.62, 0.80, 8.90, 1L),
                new DeviceTelemetrySnapshot(2L, 2L, "Aire Acondicionado Local", "Salón Principal", "Climatización", true, 1.85, 1.60, 11.20, 2L)
        ));

        List<EnergyReading> readings = queryService.handle(new GetEnergyReadingsQuery(2L, ConsumptionPeriod.DAILY, null));

        assertFalse(readings.isEmpty());
        assertEquals("00:00", readings.getFirst().label());
        double summedKwh = Math.round(readings.stream().mapToDouble(EnergyReading::kwh).sum() * 100.0) / 100.0;
        assertEquals(20.10, summedKwh, 0.05);
        assertTrue(readings.stream().allMatch(r -> r.kwh() >= 0.0 && r.cost() >= 0.0));
    }

    @Test
    void handleDailyReadingsShouldReturnEmptyWhenNoMeasurementsAndNoDevicesExist() {
        when(measurementRepository.findAllByUserIdAndMeasuredAtBetween(eq(99L), any(), any()))
                .thenReturn(List.of());
        when(devicesContextFacade.fetchDevicesByUserId(99L)).thenReturn(List.of());

        List<EnergyReading> readings = queryService.handle(new GetEnergyReadingsQuery(99L, ConsumptionPeriod.DAILY, null));

        assertTrue(readings.isEmpty());
    }
}
