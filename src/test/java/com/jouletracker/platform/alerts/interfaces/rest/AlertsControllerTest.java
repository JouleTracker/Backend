package com.jouletracker.platform.alerts.interfaces.rest;

import com.jouletracker.platform.alerts.application.commandservices.AlertCommandService;
import com.jouletracker.platform.alerts.application.queryservices.AlertQueryService;
import com.jouletracker.platform.alerts.domain.model.aggregates.Alert;
import com.jouletracker.platform.alerts.domain.model.commands.CreateAlertCommand;
import com.jouletracker.platform.alerts.domain.model.commands.MarkAlertAsReadCommand;
import com.jouletracker.platform.alerts.domain.model.entities.AlertSummary;
import com.jouletracker.platform.alerts.domain.model.queries.GetActiveAlertsByUserIdQuery;
import com.jouletracker.platform.alerts.domain.model.queries.GetAlertSummaryByUserIdQuery;
import com.jouletracker.platform.alerts.domain.model.queries.GetAlertsByUserIdQuery;
import com.jouletracker.platform.alerts.domain.model.valueobjects.AlertSeverity;
import com.jouletracker.platform.alerts.domain.model.valueobjects.AlertStatus;
import com.jouletracker.platform.shared.application.result.ApplicationError;
import com.jouletracker.platform.shared.application.result.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AlertsControllerTest {

    @Mock
    private AlertCommandService alertCommandService;

    @Mock
    private AlertQueryService alertQueryService;

    private MockMvc mockMvc;
    private MockMvc summaryMockMvc;

    @BeforeEach
    void setUp() {
        AlertsController alertsController = new AlertsController(alertCommandService, alertQueryService);
        AlertSummariesController summariesController = new AlertSummariesController(alertQueryService);
        mockMvc = MockMvcBuilders.standaloneSetup(alertsController).build();
        summaryMockMvc = MockMvcBuilders.standaloneSetup(summariesController).build();
    }

    @Test
    void getAlertsShouldReturn200WithFrontendCompatibleResources() throws Exception {
        Alert alert = new Alert(
                1L, 1L, 10L, 5L,
                "Daily limit exceeded (critical): Sensor Climatización Salón",
                "Device Aire Acondicionado Local consumed 11.20 kWh today (recommended limit: 9.00 kWh/day).",
                AlertSeverity.CRITICAL, "/dispositivos", false, AlertStatus.ACTIVE,
                LocalDateTime.now().minusMinutes(5)
        );
        when(alertQueryService.handle(any(GetAlertsByUserIdQuery.class))).thenReturn(List.of(alert));

        mockMvc.perform(get("/api/v1/alerts").param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].title").value("Límite diario excedido (crítico): Sensor Climatización Salón"))
                .andExpect(jsonPath("$[0].description").value("El equipo Aire Acondicionado Local consumió 11.20 kWh hoy (límite recomendado: 9.00 kWh/día)."))
                .andExpect(jsonPath("$[0].severity").value("critical"))
                .andExpect(jsonPath("$[0].severityLabel").value("Crítica"))
                .andExpect(jsonPath("$[0].recommendedAction").isNotEmpty())
                .andExpect(jsonPath("$[0].status").value("Activa"))
                .andExpect(jsonPath("$[0].read").value(false))
                .andExpect(jsonPath("$[0].actionUrl").value("/dispositivos"));
    }

    @Test
    void getAlertsShouldTranslateSystemAlertsToEnglishWhenAcceptLanguageIsEnglish() throws Exception {
        Alert alert = new Alert(
                2L, 1L, 10L, 5L,
                "Límite diario excedido (crítico): Sensor Climatización Salón",
                "El equipo Aire Acondicionado Local consumió 11.20 kWh hoy (límite recomendado: 9.00 kWh/día).",
                AlertSeverity.CRITICAL, "/dispositivos", false, AlertStatus.ACTIVE,
                LocalDateTime.now().minusMinutes(5)
        );
        when(alertQueryService.handle(any(GetAlertsByUserIdQuery.class))).thenReturn(List.of(alert));

        mockMvc.perform(get("/api/v1/alerts")
                        .param("userId", "1")
                        .header("Accept-Language", "en-US,en;q=0.9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Daily limit exceeded (critical): Sensor Climatización Salón"))
                .andExpect(jsonPath("$[0].description").value("Device Aire Acondicionado Local consumed 11.20 kWh today (recommended limit: 9.00 kWh/day)."))
                .andExpect(jsonPath("$[0].severityLabel").value("Critical"))
                .andExpect(jsonPath("$[0].status").value("Active"));
    }

    @Test
    void getActiveCriticalAlertsShouldReturn200WithCriticalAlertsOnly() throws Exception {
        Alert criticalAlert = new Alert(
                9L, 1L, 10L, 5L,
                "Power excess detected: Aire Acondicionado",
                "Instantaneous power of 2.80 kW exceeds limit.",
                AlertSeverity.CRITICAL, "/dispositivos", false, AlertStatus.ACTIVE,
                LocalDateTime.now()
        );
        when(alertQueryService.handle(any(GetActiveAlertsByUserIdQuery.class))).thenReturn(List.of(criticalAlert));

        mockMvc.perform(get("/api/v1/alerts/critical").param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(9))
                .andExpect(jsonPath("$[0].severity").value("critical"))
                .andExpect(jsonPath("$[0].read").value(false));
    }

    @Test
    void markAlertAsReadShouldReturn200WhenFound() throws Exception {
        Alert readAlert = new Alert(
                1L, 1L, 10L, 5L,
                "Daily limit exceeded: Sensor Cocina",
                "Device Refrigeradora consumed 3.50 kWh today.",
                AlertSeverity.WARNING, "/dispositivos", true, AlertStatus.READ,
                LocalDateTime.now()
        );
        when(alertCommandService.handle(any(MarkAlertAsReadCommand.class))).thenReturn(Result.success(readAlert));

        mockMvc.perform(patch("/api/v1/alerts/1/read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.read").value(true))
                .andExpect(jsonPath("$.status").value("Leída"));
    }

    @Test
    void markAlertAsReadShouldReturn404WhenMissing() throws Exception {
        when(alertCommandService.handle(any(MarkAlertAsReadCommand.class)))
                .thenReturn(Result.failure(ApplicationError.notFound("Alert", "999")));

        mockMvc.perform(patch("/api/v1/alerts/999/read"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void getAlertSummariesShouldReturn200WithCounts() throws Exception {
        AlertSummary summary = new AlertSummary(1L, 3L, 2L, 1L);
        when(alertQueryService.handle(any(GetAlertSummaryByUserIdQuery.class))).thenReturn(summary);

        summaryMockMvc.perform(get("/api/v1/alert-summaries").param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value(1))
                .andExpect(jsonPath("$[0].totalCount").value(3))
                .andExpect(jsonPath("$[0].activeCount").value(2))
                .andExpect(jsonPath("$[0].resolvedCount").value(1));
    }

    @Test
    void createAlertShouldReturn201ForTargetedUser() throws Exception {
        Alert created = new Alert(
                10L, 2L, null, null,
                "Peak advisory",
                "High tariff window active",
                AlertSeverity.WARNING, "/consumo", false, AlertStatus.ACTIVE,
                LocalDateTime.now()
        );
        when(alertCommandService.handle(any(CreateAlertCommand.class)))
                .thenReturn(Result.success(List.of(created)));

        mockMvc.perform(post("/api/v1/alerts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": 2,
                                  "title": "Peak advisory",
                                  "message": "High tariff window active",
                                  "severity": "warning",
                                  "actionUrl": "/consumo"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.userId").value(2))
                .andExpect(jsonPath("$.severity").value("warning"));
    }

    @Test
    void createAlertShouldReturn201ArrayWhenBroadcastIsTrue() throws Exception {
        Alert a1 = new Alert(11L, 2L, null, null, "Maintenance", "Window at 22:00", AlertSeverity.INFO, "/consumo", false, AlertStatus.ACTIVE, LocalDateTime.now());
        Alert a2 = new Alert(12L, 3L, null, null, "Maintenance", "Window at 22:00", AlertSeverity.INFO, "/consumo", false, AlertStatus.ACTIVE, LocalDateTime.now());
        when(alertCommandService.handle(any(CreateAlertCommand.class)))
                .thenReturn(Result.success(List.of(a1, a2)));

        mockMvc.perform(post("/api/v1/alerts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "broadcast": true,
                                  "title": "Maintenance",
                                  "description": "Window at 22:00",
                                  "severity": "info"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].userId").value(2))
                .andExpect(jsonPath("$[1].userId").value(3));
    }

    @Test
    void createAlertShouldReturn400WhenTitleIsBlank() throws Exception {
        mockMvc.perform(post("/api/v1/alerts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": 2,
                                  "title": "",
                                  "description": "Body"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }
}
