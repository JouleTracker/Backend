package com.jouletracker.platform.iam.infrastructure.email.brevo.client;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Request payload model for Brevo v3 Transactional Email API (POST /v3/smtp/email).
 *
 * @param sender      the sender name and email
 * @param to          the list of recipients
 * @param subject     the email subject
 * @param htmlContent the raw HTML email body
 * @param textContent optional plain-text fallback body to improve inbox deliverability
 */
@NullMarked
@JsonInclude(JsonInclude.Include.NON_NULL)
public record BrevoSendSmtpEmailRequest(
        Sender sender,
        List<Recipient> to,
        String subject,
        String htmlContent,
        @Nullable String textContent) {

    public BrevoSendSmtpEmailRequest(
            Sender sender,
            List<Recipient> to,
            String subject,
            String htmlContent) {
        this(sender, to, subject, htmlContent, null);
    }

    /**
     * Sender details.
     */
    public record Sender(String name, String email) {
    }

    /**
     * Recipient details.
     */
    public record Recipient(String email, String name) {
    }
}
