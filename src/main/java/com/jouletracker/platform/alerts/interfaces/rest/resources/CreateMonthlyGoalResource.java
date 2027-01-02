package com.jouletracker.platform.alerts.interfaces.rest.resources;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Request body to create a monthly energy consumption goal in kWh (US-28).
 */
@Schema(description = "Request body to create a monthly energy consumption goal")
public record CreateMonthlyGoalResource(
        @Schema(description = "Owner user identifier", example = "1")
        Long userId,

        @NotNull(message = "La meta mensual en kWh es obligatoria")
        @DecimalMin(value = "1.0", message = "La meta mensual debe ser al menos 1 kWh")
        @DecimalMax(value = "100000.0", message = "La meta mensual no puede superar 100,000 kWh")
        @Schema(description = "Monthly consumption target in kWh", example = "250.0")
        Double targetKwh,

        @Min(value = 2000, message = "El año debe ser mayor o igual a 2000")
        @Max(value = 2100, message = "El año debe ser menor o igual a 2100")
        @Schema(description = "Target year (defaults to current year)", example = "2026")
        Integer year,

        @Min(value = 1, message = "El mes debe estar entre 1 y 12")
        @Max(value = 12, message = "El mes debe estar entre 1 y 12")
        @Schema(description = "Target month 1-12 (defaults to current month)", example = "11")
        Integer month
) {
}