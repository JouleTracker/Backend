package com.jouletracker.platform.shared.interfaces.rest.transform;

import com.jouletracker.platform.shared.application.result.ApplicationError;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

import java.net.URI;
import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * Assembler for transforming {@link ApplicationError} instances into RFC 9457 {@link ProblemDetail} responses.
 */
@NullMarked
public final class ProblemDetailFromApplicationErrorAssembler {

    private static final String MESSAGES_BASENAME = "messages";
    private static final String ERROR_TYPE_PREFIX = "/api/v1/errors/";
    private static final String REQUEST_BODY_FIELD = "request-body";

    private ProblemDetailFromApplicationErrorAssembler() {
    }

    /**
     * Transforms an {@link ApplicationError} into a Spring {@link ProblemDetail}.
     *
     * @param error the application error to transform
     * @return the assembled ProblemDetail
     */
    public static ProblemDetail toProblemDetailFromApplicationError(ApplicationError error) {
        HttpStatusCode status = toStatusFromErrorCode(error.code());
        String localizedMessage = toLocalizedMessageFromApplicationError(error);

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, localizedMessage);
        problemDetail.setType(toProblemTypeUri(error.code()));
        problemDetail.setTitle(toProblemTitle(error.code(), status));
        problemDetail.setProperty("code", error.code());

        if (hasDetails(error)) {
            problemDetail.setProperty("details", error.details());
        }

        if ("VALIDATION_ERROR".equals(error.code())
                && error.field() != null
                && !error.field().isBlank()
                && !REQUEST_BODY_FIELD.equals(error.field())) {
            String paramMessage = hasDetails(error) ? error.details() : localizedMessage;
            problemDetail.setProperty("invalidParams", List.of(Map.of(
                    "field", error.field(),
                    "message", paramMessage
            )));
        }

        return problemDetail;
    }

    /**
     * Transforms an {@link ApplicationError} into a {@link ResponseEntity} containing a {@link ProblemDetail}.
     *
     * @param error the application error to transform
     * @return response entity with corresponding HTTP status and ProblemDetail body
     */
    public static ResponseEntity<ProblemDetail> toResponseFromApplicationError(ApplicationError error) {
        ProblemDetail problemDetail = toProblemDetailFromApplicationError(error);
        return ResponseEntity.status(problemDetail.getStatus()).body(problemDetail);
    }

    private static URI toProblemTypeUri(String errorCode) {
        String slug = switch (errorCode) {
            case "VALIDATION_ERROR" -> "validation-error";
            case "UNAUTHORIZED", "INVALID_CREDENTIALS" -> "unauthorized";
            case "FORBIDDEN", "UNVERIFIED_EMAIL", "EMAIL_NOT_VERIFIED" -> "forbidden";
            case "BUSINESS_RULE_VIOLATION" -> "business-rule-violation";
            case "UNEXPECTED_ERROR" -> "unexpected-error";
            case String s when s.endsWith("_NOT_FOUND") -> "not-found";
            case String s when s.endsWith("_CONFLICT") -> "conflict";
            default -> errorCode.toLowerCase(Locale.ROOT).replace('_', '-');
        };
        return URI.create(ERROR_TYPE_PREFIX + slug);
    }

    private static String toProblemTitle(String errorCode, HttpStatusCode status) {
        return switch (errorCode) {
            case "VALIDATION_ERROR" -> toLocalizedMessageWithFallback("error.title.validation", "Error de validación");
            case "UNAUTHORIZED", "INVALID_CREDENTIALS" -> toLocalizedMessageWithFallback("error.title.unauthorized", "No autorizado");
            case "FORBIDDEN", "UNVERIFIED_EMAIL", "EMAIL_NOT_VERIFIED" -> toLocalizedMessageWithFallback("error.title.forbidden", "Acceso denegado");
            case "BUSINESS_RULE_VIOLATION" -> toLocalizedMessageWithFallback("error.title.business-rule", "Violación de regla de negocio");
            case String s when s.endsWith("_NOT_FOUND") -> toLocalizedMessageWithFallback("error.title.not-found", "Recurso no encontrado");
            case String s when s.endsWith("_CONFLICT") -> toLocalizedMessageWithFallback("error.title.conflict", "Conflicto de recurso");
            default -> status instanceof HttpStatus httpStatus ? httpStatus.getReasonPhrase() : "Error";
        };
    }

    private static String toLocalizedMessageFromApplicationError(ApplicationError error) {
        if ("VALIDATION_ERROR".equals(error.code()) && hasDetails(error)) {
            return error.details();
        }

        String specificKey = toSpecificMessageKeyFromErrorCode(error.code());
        String specificMessage = toLocalizedMessageOrNull(specificKey, error.details(), toEntityNameFromErrorCode(error.code()));
        if (specificMessage != null) {
            return specificMessage;
        }

        if (error.code().endsWith("_CONFLICT") && hasDetails(error)) {
            return error.details();
        }

        String fallbackKey = toMessageKeyFromErrorCode(error.code());
        return toLocalizedMessageWithFallback(
                fallbackKey,
                error.message(),
                error.details(),
                toEntityNameFromErrorCode(error.code())
        );
    }

    private static boolean hasDetails(ApplicationError error) {
        return error.details() != null && !error.details().isBlank();
    }

    private static String toSpecificMessageKeyFromErrorCode(String errorCode) {
        return "error.%s.message".formatted(errorCode.toLowerCase(Locale.ROOT).replace('_', '-'));
    }

    private static String toMessageKeyFromErrorCode(String errorCode) {
        return switch (errorCode) {
            case "VALIDATION_ERROR" -> "error.validation.message";
            case "UNAUTHORIZED", "INVALID_CREDENTIALS" -> "error.invalid-credentials.message";
            case "FORBIDDEN" -> "error.forbidden.message";
            case "UNVERIFIED_EMAIL", "EMAIL_NOT_VERIFIED" -> "error.unverified-email.message";
            case "BUSINESS_RULE_VIOLATION" -> "error.business-rule.message";
            case "UNEXPECTED_ERROR" -> "error.unexpected.message";
            case String s when s.endsWith("_NOT_FOUND") -> "error.not-found.message";
            case String s when s.endsWith("_CONFLICT") -> "error.conflict.message";
            default -> "error.generic.message";
        };
    }

    private static String toEntityNameFromErrorCode(String errorCode) {
        if (errorCode.endsWith("_NOT_FOUND")) {
            return errorCode.replace("_NOT_FOUND", "").toLowerCase(Locale.ROOT);
        }
        if (errorCode.endsWith("_CONFLICT")) {
            return errorCode.replace("_CONFLICT", "").toLowerCase(Locale.ROOT);
        }
        return "resource";
    }

    private static @Nullable String toLocalizedMessageOrNull(String key, Object... args) {
        Locale locale = LocaleContextHolder.getLocale();
        try {
            ResourceBundle bundle = ResourceBundle.getBundle(MESSAGES_BASENAME, locale);
            if (!bundle.containsKey(key)) {
                return null;
            }
            String template = bundle.getString(key);
            return MessageFormat.format(template, args);
        } catch (MissingResourceException ex) {
            return null;
        }
    }

    private static String toLocalizedMessageWithFallback(String key, String fallback, Object... args) {
        Locale locale = LocaleContextHolder.getLocale();
        try {
            ResourceBundle bundle = ResourceBundle.getBundle(MESSAGES_BASENAME, locale);
            if (!bundle.containsKey(key)) {
                return fallback;
            }
            String template = bundle.getString(key);
            return MessageFormat.format(template, args);
        } catch (MissingResourceException ex) {
            return fallback;
        }
    }

    /**
     * Determines the appropriate HTTP status code for a given error code.
     *
     * @param errorCode the error code string (e.g., "PROFILE_NOT_FOUND", "VALIDATION_ERROR")
     * @return the corresponding HttpStatus
     */
    public static HttpStatusCode toStatusFromErrorCode(String errorCode) {
        return switch (errorCode) {
            case "VALIDATION_ERROR" -> HttpStatus.BAD_REQUEST;
            case "UNAUTHORIZED", "INVALID_CREDENTIALS" -> HttpStatus.UNAUTHORIZED;
            case "FORBIDDEN", "UNVERIFIED_EMAIL", "EMAIL_NOT_VERIFIED" -> HttpStatus.FORBIDDEN;
            case String s when s.endsWith("_NOT_FOUND") -> HttpStatus.NOT_FOUND;
            case "BUSINESS_RULE_VIOLATION" -> HttpStatusCode.valueOf(422);
            case String s when s.endsWith("_CONFLICT") -> HttpStatus.CONFLICT;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }
}
