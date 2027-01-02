package com.jouletracker.platform.shared.application.result;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Represents an error that occurred in the application layer.
 * Designed to be easily mapped to HTTP responses and provide structured error information.
 *
 * @param code     A machine-readable error code (e.g., "PROFILE_ALREADY_EXISTS", "STUDENT_NOT_FOUND")
 * @param message  A human-readable error message
 * @param details  Optional additional context about the error
 * @param field    Optional field or concept name associated with a validation error
 */
@NullMarked
public record ApplicationError(
        String code,
        String message,
        @Nullable String details,
        @Nullable String field) {

    /**
     * Creates an ApplicationError with code and message only.
     */
    public ApplicationError(String code, String message) {
        this(code, message, null, null);
    }

    /**
     * Creates an ApplicationError with code, message, and details.
     */
    public ApplicationError(String code, String message, @Nullable String details) {
        this(code, message, details, null);
    }

    /**
     * Validation error: input data is invalid or violates constraints
     */
    public static ApplicationError validationError(String fieldOrConcept, String reason) {
        return new ApplicationError(
                "VALIDATION_ERROR",
                "Validation failed: %s".formatted(fieldOrConcept),
                reason,
                fieldOrConcept);
    }

    /**
     * Not found error: the requested resource does not exist
     */
    public static ApplicationError notFound(String resourceType, String identifier) {
        return new ApplicationError(
                "%s_NOT_FOUND".formatted(resourceType.toUpperCase()),
                "%s not found: %s".formatted(resourceType, identifier),
                null);
    }

    /**
     * Business rule violation error: operation violates domain constraints
     */
    public static ApplicationError businessRuleViolation(String rule, String reason) {
        return new ApplicationError(
                "BUSINESS_RULE_VIOLATION",
                "Business rule violation: %s".formatted(rule),
                reason);
    }

    /**
     * Conflict error: operation cannot be completed due to conflicting state
     */
    public static ApplicationError conflict(String resource, String reason) {
        return new ApplicationError(
                "%s_CONFLICT".formatted(resource.toUpperCase()),
                "Conflict with %s".formatted(resource),
                reason);
    }

    /**
     * Unauthorized error: authentication failed or credentials are invalid
     */
    public static ApplicationError unauthorized(String reason) {
        return new ApplicationError(
                "UNAUTHORIZED",
                "Unauthorized: %s".formatted(reason),
                reason);
    }

    /**
     * Forbidden error: account is not verified or access is disallowed
     */
    public static ApplicationError forbidden(String reason) {
        return new ApplicationError(
                "FORBIDDEN",
                "Forbidden: %s".formatted(reason),
                reason);
    }

    /**
     * Unexpected error: something went wrong that shouldn't have
     */
    public static ApplicationError unexpected(String context, String reason) {
        return new ApplicationError(
                "UNEXPECTED_ERROR",
                "Unexpected error in %s".formatted(context),
                reason);
    }
}
