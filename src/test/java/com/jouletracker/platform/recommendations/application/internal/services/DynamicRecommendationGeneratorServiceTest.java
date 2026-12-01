package com.jouletracker.platform.recommendations.application.internal.services;

import com.jouletracker.platform.devices.interfaces.acl.DeviceTelemetrySnapshot;
import com.jouletracker.platform.devices.interfaces.acl.DevicesContextFacade;
import com.jouletracker.platform.devices.interfaces.acl.SensorThresholdSnapshot;
import com.jouletracker.platform.energy.interfaces.acl.EnergyContextFacade;
import com.jouletracker.platform.recommendations.domain.model.aggregates.Recommendation;
import com.jouletracker.platform.recommendations.domain.repositories.RecommendationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DynamicRecommendationGeneratorServiceTest {

    @Mock
    private RecommendationRepository recommendationRepository;

    @Mock
    private DevicesContextFacade devicesContextFacade;

    @Mock
    private EnergyContextFacade energyContextFacade;

    @InjectMocks
    private DynamicRecommendationGeneratorService generatorService;

    @Test
    void shouldGenerateActionableSpanishRecommendationsForBusinessDevices() {
        List<DeviceTelemetrySnapshot> devices = List.of(
                new DeviceTelemetrySnapshot(1L, 2L, "Congeladora Comercial", "Cocina Industrial", "Refrigeración", true, 0.62, 0.80, 8.90, 1L),
                new DeviceTelemetrySnapshot(2L, 2L, "Vitrina Exhibidora", "Salón Principal", "Refrigeración", true, 0.48, 0.60, 6.40, 2L),
                new DeviceTelemetrySnapshot(3L, 2L, "Aire Acondicionado Local", "Salón Principal", "Climatización", true, 1.85, 1.60, 11.20, 2L),
                new DeviceTelemetrySnapshot(4L, 2L, "Terminal POS y Servidor", "Caja y Oficina", "Cómputo", true, 0.24, 0.50, 2.85, 3L)
        );
        List<SensorThresholdSnapshot> sensors = List.of(
                new SensorThresholdSnapshot(10L, 2L, "Sensor Climatización Salón", 3L, "Aire Acondicionado Local", 1.85, 11.20, 9.00, 1.60, 2L)
        );

        when(devicesContextFacade.fetchDevicesByUserId(2L)).thenReturn(devices);
        when(devicesContextFacade.fetchSensorThresholdsByUserId(2L)).thenReturn(sensors);
        when(energyContextFacade.fetchRecentDeviceConsumptionKwh(2L, 30)).thenReturn(Map.of(3L, 320.0));

        AtomicLong idGen = new AtomicLong(100L);
        when(recommendationRepository.save(any(Recommendation.class))).thenAnswer(inv -> {
            Recommendation rec = inv.getArgument(0);
            rec.setId(idGen.incrementAndGet());
            return rec;
        });

        List<Recommendation> generated = generatorService.generateMissingRecommendations(2L, List.of());

        assertEquals(4, generated.size());
        Recommendation topRec = generated.getFirst();
        assertTrue(topRec.getTitle().contains("Aire Acondicionado Local"));
        assertEquals("Climatización", topRec.getCategory());
        assertTrue(topRec.getEstimatedSavingKwh() > 50.0);
        assertTrue(topRec.getEstimatedSavingAmount() > 35.0);
        assertTrue(topRec.getDescription().contains("1.85 kW"));

        assertTrue(generated.stream().anyMatch(r -> r.getCategory().equals("Refrigeración") && r.getTitle().contains("Congeladora Comercial")));
        assertTrue(generated.stream().anyMatch(r -> r.getCategory().equals("Refrigeración") && r.getTitle().contains("Vitrina Exhibidora")));
        assertTrue(generated.stream().anyMatch(r -> r.getCategory().equals("Oficina / POS") && r.getTitle().contains("Terminal POS y Servidor")));
    }

    @Test
    void shouldAvoidDuplicatesAndGenerateOnlyForNewlyRegisteredDevices() {
        DeviceTelemetrySnapshot existingDevice = new DeviceTelemetrySnapshot(
                1L, 2L, "Aire Acondicionado Local", "Salón Principal", "Climatización", true, 1.85, 1.60, 11.20, 2L
        );
        DeviceTelemetrySnapshot newDevice = new DeviceTelemetrySnapshot(
                2L, 2L, "Iluminación Vitrina LED", "Salón Principal", "Iluminación", true, 0.35, 0.50, 3.20, 2L
        );
        Recommendation existingRec = new Recommendation(
                50L, 2L, "Optimiza la climatización de Aire Acondicionado Local", "Descripción existente",
                65.0, 45.5, "Climatización", false, LocalDateTime.now()
        );

        when(devicesContextFacade.fetchDevicesByUserId(2L)).thenReturn(List.of(existingDevice, newDevice));
        when(devicesContextFacade.fetchSensorThresholdsByUserId(2L)).thenReturn(List.of());
        when(energyContextFacade.fetchRecentDeviceConsumptionKwh(2L, 30)).thenReturn(Map.of());
        when(recommendationRepository.save(any(Recommendation.class))).thenAnswer(inv -> inv.getArgument(0));

        List<Recommendation> created = generatorService.generateMissingRecommendations(2L, List.of(existingRec));

        assertEquals(1, created.size());
        assertEquals("Iluminación", created.getFirst().getCategory());
        assertTrue(created.getFirst().getTitle().contains("Iluminación Vitrina LED"));
        verify(recommendationRepository, times(1)).save(any(Recommendation.class));
    }

    @Test
    void shouldReturnEmptyWhenUserHasNoDevices() {
        when(devicesContextFacade.fetchDevicesByUserId(9L)).thenReturn(List.of());

        List<Recommendation> created = generatorService.generateMissingRecommendations(9L, List.of());

        assertTrue(created.isEmpty());
        verifyNoInteractions(recommendationRepository);
    }
}
