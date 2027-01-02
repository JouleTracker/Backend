package com.jouletracker.platform.shared.interfaces.rest.transform;

import com.jouletracker.platform.shared.application.result.ApplicationError;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("ProblemDetailFromApplicationErrorAssembler Tests")
class ProblemDetailFromApplicationErrorAssemblerTest {

    @Test
    @DisplayName("Should populate detail and invalidParams for field-scoped validation error")
    void shouldPopulateDetailAndInvalidParamsForValidationError() {
        String message = "El período 2026-10 no puede ser anterior al mes actual (2026-11).";
        ApplicationError error = ApplicationError.validationError("period", message);

        ProblemDetail problemDetail = ProblemDetailFromApplicationErrorAssembler.toProblemDetailFromApplicationError(error);

        assertEquals(400, problemDetail.getStatus());
        assertEquals("Error de validación", problemDetail.getTitle());
        assertEquals(message, problemDetail.getDetail());
        assertNotNull(problemDetail.getProperties());
        assertEquals(message, problemDetail.getProperties().get("details"));

        @SuppressWarnings("unchecked")
        List<Map<String, String>> invalidParams =
                (List<Map<String, String>>) problemDetail.getProperties().get("invalidParams");
        assertNotNull(invalidParams);
        assertEquals(1, invalidParams.size());
        assertEquals("period", invalidParams.getFirst().get("field"));
        assertEquals(message, invalidParams.getFirst().get("message"));
    }

    @Test
    @DisplayName("Should not auto-populate invalidParams when field is request-body sentinel")
    void shouldNotAutoPopulateInvalidParamsForRequestBodySentinel() {
        ApplicationError error = ApplicationError.validationError("request-body", "Campo targetKwh: inválido");

        ProblemDetail problemDetail = ProblemDetailFromApplicationErrorAssembler.toProblemDetailFromApplicationError(error);

        assertEquals(400, problemDetail.getStatus());
        assertEquals("Error de validación", problemDetail.getTitle());
        assertNotNull(problemDetail.getProperties());
        assertNull(problemDetail.getProperties().get("invalidParams"));
    }

    @Test
    @DisplayName("Should expose clear detail for conflict without specific message key")
    void shouldExposeClearDetailForConflictWithoutSpecificMessageKey() {
        String message = "Ya existe una meta mensual para el período 2026-11.";
        ApplicationError error = ApplicationError.conflict("MONTHLY_GOAL", message);

        ProblemDetail problemDetail = ProblemDetailFromApplicationErrorAssembler.toProblemDetailFromApplicationError(error);

        assertEquals(409, problemDetail.getStatus());
        assertEquals("Conflicto de recurso", problemDetail.getTitle());
        assertEquals(message, problemDetail.getDetail());
        assertNotNull(problemDetail.getProperties());
        assertEquals(message, problemDetail.getProperties().get("details"));
    }

    @Test
    @DisplayName("Should preserve specific localized message for USER conflict")
    void shouldPreserveSpecificLocalizedMessageForUserConflict() {
        ApplicationError error = ApplicationError.conflict("USER", "already exists");

        ProblemDetail problemDetail = ProblemDetailFromApplicationErrorAssembler.toProblemDetailFromApplicationError(error);

        assertEquals(409, problemDetail.getStatus());
        assertEquals("Conflicto de recurso", problemDetail.getTitle());
        assertEquals("El usuario ya existe", problemDetail.getDetail());
    }
}
