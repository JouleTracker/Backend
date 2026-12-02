
package com.jouletracker.platform.iam.infrastructure.email.brevo;

import com.jouletracker.platform.iam.domain.model.valueobjects.EmailAddress;
import com.jouletracker.platform.iam.domain.services.EmailService;
import com.jouletracker.platform.iam.infrastructure.configuration.PasswordResetTokenProperties;
import com.jouletracker.platform.iam.infrastructure.configuration.VerificationTokenProperties;
import com.jouletracker.platform.iam.infrastructure.email.brevo.client.BrevoRestClient;
import com.jouletracker.platform.iam.infrastructure.email.brevo.client.BrevoSendSmtpEmailRequest;
import com.jouletracker.platform.shared.infrastructure.configuration.ApplicationProperties;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.util.HtmlUtils;

import java.time.Year;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;

/**
 * Adapter implementing {@link EmailService} using Brevo's transactional email API.
 *
 * <p>When managed by Spring, email delivery is dispatched asynchronously on a Java 21
 * virtual-thread executor (and deferred until {@code afterCommit} when invoked inside an
 * active database transaction) so registration, verification resend, and password recovery
 * endpoints respond immediately without holding DB connections open during external HTTP I/O.</p>
 */
@Service
@NullMarked
public class BrevoEmailService implements EmailService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(BrevoEmailService.class);

    private static final Executor DIRECT_EXECUTOR = Runnable::run;
    private static final Locale DEFAULT_LOCALE = Locale.forLanguageTag("es");

    private final BrevoRestClient brevoRestClient;
    private final BrevoProperties properties;
    private final ApplicationProperties applicationProperties;
    private final VerificationTokenProperties verificationTokenProperties;
    private final PasswordResetTokenProperties passwordResetTokenProperties;
    private final Executor emailTaskExecutor;

    @Autowired
    public BrevoEmailService(
            BrevoRestClient brevoRestClient,
            BrevoProperties properties,
            ApplicationProperties applicationProperties,
            VerificationTokenProperties verificationTokenProperties,
            PasswordResetTokenProperties passwordResetTokenProperties,
            @Qualifier(EmailAsyncConfiguration.EMAIL_TASK_EXECUTOR) Executor emailTaskExecutor) {

        this.brevoRestClient = brevoRestClient;
        this.properties = properties;
        this.applicationProperties = applicationProperties;
        this.verificationTokenProperties = verificationTokenProperties;
        this.passwordResetTokenProperties = passwordResetTokenProperties;
        this.emailTaskExecutor = emailTaskExecutor;
    }

    public BrevoEmailService(
            BrevoRestClient brevoRestClient,
            BrevoProperties properties,
            ApplicationProperties applicationProperties,
            VerificationTokenProperties verificationTokenProperties,
            PasswordResetTokenProperties passwordResetTokenProperties) {

        this(
                brevoRestClient,
                properties,
                applicationProperties,
                verificationTokenProperties,
                passwordResetTokenProperties,
                DIRECT_EXECUTOR
        );
    }

    public BrevoEmailService(
            BrevoRestClient brevoRestClient,
            BrevoProperties properties,
            ApplicationProperties applicationProperties,
            VerificationTokenProperties verificationTokenProperties) {

        this(
                brevoRestClient,
                properties,
                applicationProperties,
                verificationTokenProperties,
                new PasswordResetTokenProperties(),
                DIRECT_EXECUTOR
        );
    }

    @Override
    public void sendVerificationEmail(
            EmailAddress recipient,
            String recipientName,
            String verificationToken) {

        String verificationUrl =
                applicationProperties.buildEmailVerificationUrl(
                        verificationToken
                );

        String greetingName = formatGreetingName(recipientName);

        var sender = new BrevoSendSmtpEmailRequest.Sender(
                properties.getSenderName(),
                properties.getSenderEmail()
        );

        var to = List.of(
                new BrevoSendSmtpEmailRequest.Recipient(
                        recipient.value(),
                        greetingName
                )
        );

        String subject = "Confirm your JouleTracker account";

        String htmlContent = buildVerificationHtmlContent(
                greetingName,
                verificationUrl
        );

        String textContent = buildVerificationTextContent(
                greetingName,
                verificationUrl
        );

        var request = new BrevoSendSmtpEmailRequest(
                sender,
                to,
                subject,
                htmlContent,
                textContent
        );

        dispatchEmail(
                "verificación de cuenta",
                recipient,
                request
        );
    }

    @Override
    public void sendPasswordResetEmail(
            EmailAddress recipient,
            String recipientName,
            String resetToken) {
        sendPasswordResetEmail(recipient, recipientName, resetToken, DEFAULT_LOCALE);
    }

    @Override
    public void sendPasswordResetEmail(
            EmailAddress recipient,
            String recipientName,
            String resetToken,
            @Nullable Locale locale) {

        boolean useEnglish = isEnglishLocale(locale);

        String resetUrl =
                applicationProperties.buildPasswordResetUrl(resetToken);

        String greetingName = formatGreetingName(recipientName);

        var sender = new BrevoSendSmtpEmailRequest.Sender(
                properties.getSenderName(),
                properties.getSenderEmail()
        );

        var to = List.of(
                new BrevoSendSmtpEmailRequest.Recipient(
                        recipient.value(),
                        greetingName
                )
        );

        String subject = useEnglish
                ? "Reset your JouleTracker password"
                : "Restablece tu contraseña de JouleTracker";

        String htmlContent = buildPasswordResetHtmlContent(
                greetingName,
                resetUrl,
                useEnglish
        );

        String textContent = buildPasswordResetTextContent(
                greetingName,
                resetUrl,
                useEnglish
        );

        var request = new BrevoSendSmtpEmailRequest(
                sender,
                to,
                subject,
                htmlContent,
                textContent
        );

        dispatchEmail(
                "recuperación de contraseña",
                recipient,
                request
        );
    }

    /**
     * TS-19: Delivers a critical energy alert to one recipient.
     */
    @Override
    public void sendCriticalAlertEmail(
            EmailAddress recipient,
            String recipientName,
            String alertTitle,
            String alertDescription,
            String sensorName,
            String businessAreaName) {

        String greetingName = formatGreetingName(recipientName);

        var sender = new BrevoSendSmtpEmailRequest.Sender(
                properties.getSenderName(),
                properties.getSenderEmail()
        );

        var to = List.of(
                new BrevoSendSmtpEmailRequest.Recipient(
                        recipient.value(),
                        greetingName
                )
        );

        String subject =
                "JouleTracker | Alerta crítica de consumo energético";

        String htmlContent = buildCriticalAlertHtmlContent(
                greetingName,
                alertTitle,
                alertDescription,
                sensorName,
                businessAreaName
        );

        String textContent = buildCriticalAlertTextContent(
                greetingName,
                alertTitle,
                alertDescription,
                sensorName,
                businessAreaName
        );

        var request = new BrevoSendSmtpEmailRequest(
                sender,
                to,
                subject,
                htmlContent,
                textContent
        );

        dispatchEmail(
                "alerta crítica de consumo",
                recipient,
                request
        );
    }

    /**
     * TS-19: Builds the HTML template for critical energy alerts.
     */
    private String buildCriticalAlertHtmlContent(
            String recipientName,
            String alertTitle,
            String alertDescription,
            String sensorName,
            String businessAreaName) {

        return """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                    <meta charset="utf-8">
                    <title>Alerta crítica - JouleTracker</title>
                </head>
                <body style="font-family:Arial,sans-serif;background:#f4f6f8;margin:0;padding:24px;color:#1a202c;">
                    <div style="max-width:580px;margin:0 auto;background:#ffffff;border-radius:8px;padding:32px;">
                        <p style="color:#b91c1c;font-weight:bold;">
                            JOULETRACKER | ALERTA CRÍTICA
                        </p>

                        <h1 style="font-size:22px;">%s</h1>

                        <p>Hola <strong>%s</strong>,</p>

                        <p>
                            Se ha detectado una condición crítica
                            de consumo energético.
                        </p>

                        <div style="background:#fef2f2;border-left:4px solid #b91c1c;padding:16px;">
                            <p><strong>Sensor:</strong> %s</p>
                            <p><strong>Área:</strong> %s</p>
                            <p><strong>Detalle:</strong> %s</p>
                        </div>

                        <p>
                            Revisa las mediciones y los límites
                            configurados en JouleTracker.
                        </p>

                        <hr style="border:0;border-top:1px solid #e2e8f0;">

                        <p style="font-size:13px;color:#718096;">
                            Notificación automática de JouleTracker.
                            &copy; %s.
                        </p>
                    </div>
                </body>
                </html>
                """.formatted(
                HtmlUtils.htmlEscape(alertTitle),
                HtmlUtils.htmlEscape(recipientName),
                HtmlUtils.htmlEscape(sensorName),
                HtmlUtils.htmlEscape(businessAreaName),
                HtmlUtils.htmlEscape(alertDescription),
                Year.now().getValue()
        );
    }

    static String formatGreetingName(
            @Nullable String recipientName) {

        if (recipientName == null || recipientName.isBlank()) {
            return "";
        }

        String[] tokens = recipientName.trim().split("\\s+");

        if (tokens.length % 2 == 0) {

            int half = tokens.length / 2;

            String firstHalf = String.join(
                    " ",
                    java.util.Arrays.copyOfRange(
                            tokens, 0, half
                    )
            );

            String secondHalf = String.join(
                    " ",
                    java.util.Arrays.copyOfRange(
                            tokens, half, tokens.length
                    )
            );

            if (firstHalf.equalsIgnoreCase(secondHalf)) {
                return firstHalf;
            }
        }

        return String.join(" ", tokens);
    }

    static String formatGreetingName(
            @Nullable String firstName,
            @Nullable String lastName) {

        String cleanFirst =
                firstName == null ? "" : firstName.trim();

        String cleanLast =
                lastName == null ? "" : lastName.trim();

        if (cleanFirst.isEmpty()) {
            return formatGreetingName(cleanLast);
        }

        if (cleanLast.isEmpty()
                || cleanFirst.equalsIgnoreCase(cleanLast)) {

            return cleanFirst;
        }

        return cleanFirst + " " + cleanLast;
    }

    private void dispatchEmail(
            String emailType,
            EmailAddress recipient,
            BrevoSendSmtpEmailRequest request) {

        String maskedRecipient = maskEmail(recipient.value());
        String senderEmail = properties.getSenderEmail();
        String apiUrl = properties.getApiUrl();

        if (properties.hasMissingApiKey()) {

            LOGGER.error(
                    "No se puede enviar correo de {} vía Brevo: BREVO_API_KEY no está configurada o está vacía (destinatario={}, remitente={}, endpoint={}).",
                    emailType,
                    maskedRecipient,
                    senderEmail,
                    apiUrl
            );

        } else if (properties.hasPlaceholderApiKey()) {

            LOGGER.warn(
                    "BREVO_API_KEY parece contener un valor de marcador de posición (placeholder); la API de Brevo probablemente rechazará el envío de {} con HTTP 401 (destinatario={}, remitente={}, endpoint={}).",
                    emailType,
                    maskedRecipient,
                    senderEmail,
                    apiUrl
            );
        }

        if (senderEmail == null || senderEmail.isBlank()) {

            LOGGER.warn(
                    "BREVO_SENDER_EMAIL está vacía al intentar enviar correo de {} (destinatario={}, endpoint={}).",
                    emailType,
                    maskedRecipient,
                    apiUrl
            );
        }

        if (emailTaskExecutor == DIRECT_EXECUTOR) {
            executeDispatch(emailType, maskedRecipient, senderEmail, apiUrl, request, true);
            return;
        }

        Runnable asyncTask = () -> emailTaskExecutor.execute(
                () -> executeDispatch(emailType, maskedRecipient, senderEmail, apiUrl, request, false)
        );

        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            LOGGER.info(
                    "Correo de {} encolado para envío asíncrono tras confirmar transacción (destinatario={}, remitente={}).",
                    emailType,
                    maskedRecipient,
                    senderEmail
            );
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    asyncTask.run();
                }
            });
        } else {
            asyncTask.run();
        }
    }

    private void executeDispatch(
            String emailType,
            String maskedRecipient,
            @Nullable String senderEmail,
            String apiUrl,
            BrevoSendSmtpEmailRequest request,
            boolean propagateFailure) {

        LOGGER.info(
                "Iniciando envío de correo de {} vía Brevo (destinatario={}, remitente={}, endpoint={}).",
                emailType,
                maskedRecipient,
                senderEmail,
                apiUrl
        );

        try {

            brevoRestClient.sendTransactionalEmail(request);

            LOGGER.info(
                    "Correo de {} aceptado por Brevo (destinatario={}, remitente={}).",
                    emailType,
                    maskedRecipient,
                    senderEmail
            );

        } catch (RuntimeException ex) {

            LOGGER.error(
                    "Fallo al enviar correo de {} vía Brevo (destinatario={}, remitente={}, endpoint={}): {}",
                    emailType,
                    maskedRecipient,
                    senderEmail,
                    apiUrl,
                    ex.getMessage()
            );

            if (propagateFailure) {
                throw ex;
            }
        }
    }

    static String maskEmail(String email) {

        int atIndex = email.indexOf('@');

        if (atIndex <= 0 || atIndex == email.length() - 1) {
            return "***";
        }

        String local = email.substring(0, atIndex);
        String domain = email.substring(atIndex);

        return local.charAt(0) + "***" + domain;
    }

    private String buildVerificationHtmlContent(
            String recipientName,
            String verificationUrl) {

        return """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta charset="utf-8">
                    <title>Confirm Your JouleTracker Account</title>
                    <style>
                        body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; background-color: #f4f6f8; margin: 0; padding: 24px; }
                        .container { max-width: 580px; margin: 0 auto; background: #ffffff; border-radius: 8px; padding: 32px; box-shadow: 0 2px 4px rgba(0,0,0,0.05); }
                        .header { text-align: center; margin-bottom: 24px; }
                        .title { color: #1a202c; font-size: 22px; font-weight: 700; }
                        .content { color: #4a5568; line-height: 1.6; font-size: 15px; }
                        .button-container { text-align: center; margin: 32px 0; }
                        .button { background-color: #0284c7; color: #ffffff !important; padding: 12px 28px; border-radius: 6px; text-decoration: none; font-weight: 600; display: inline-block; }
                        .footer { margin-top: 32px; font-size: 13px; color: #718096; text-align: center; border-top: 1px solid #e2e8f0; padding-top: 16px; }
                    </style>
                </head>
                <body>
                    <div class="container">
                        <div class="header">
                            <h1 class="title">Welcome to JouleTracker!</h1>
                        </div>
                        <div class="content">
                            <p>Hello <strong>%s</strong>,</p>
                            <p>Thank you for registering on JouleTracker Platform. To activate your account and start monitoring energy metrics, please verify your email address by clicking the button below:</p>
                            <div class="button-container">
                                <a href="%s" class="button" target="_blank">Verify Email Address</a>
                            </div>
                            <p>This verification link is single-use and will expire in <strong>%d hours</strong>.</p>
                            <p>If you did not create an account on JouleTracker, you can safely ignore this email.</p>
                        </div>
                        <div class="footer">
                            <p>&copy; %s JouleTracker Platform. All rights reserved.</p>
                        </div>
                    </div>
                </body>
                </html>
                """.formatted(
                recipientName,
                verificationUrl,
                verificationTokenProperties.getValidityHours(),
                String.valueOf(Year.now().getValue())
        );
    }

    private static boolean isEnglishLocale(@Nullable Locale locale) {
        return locale != null && "en".equalsIgnoreCase(locale.getLanguage());
    }

    private String buildPasswordResetHtmlContent(
            String recipientName,
            String resetUrl,
            boolean useEnglish) {

        String escapedName = HtmlUtils.htmlEscape(recipientName);
        String escapedUrl = HtmlUtils.htmlEscape(resetUrl);
        int validityMinutes = passwordResetTokenProperties.getValidityMinutes();
        String currentYear = String.valueOf(Year.now().getValue());

        if (useEnglish) {
            return """
                    <!DOCTYPE html>
                    <html lang="en">
                    <head>
                        <meta charset="utf-8">
                        <title>Reset Your JouleTracker Password</title>
                        <style>
                            body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; background-color: #f4f6f8; margin: 0; padding: 24px; }
                            .container { max-width: 580px; margin: 0 auto; background: #ffffff; border-radius: 8px; padding: 32px; box-shadow: 0 2px 4px rgba(0,0,0,0.05); }
                            .header { text-align: center; margin-bottom: 24px; }
                            .title { color: #1a202c; font-size: 22px; font-weight: 700; }
                            .content { color: #4a5568; line-height: 1.6; font-size: 15px; }
                            .button-container { text-align: center; margin: 32px 0; }
                            .button { background-color: #0284c7; color: #ffffff !important; padding: 12px 28px; border-radius: 6px; text-decoration: none; font-weight: 600; display: inline-block; }
                            .footer { margin-top: 32px; font-size: 13px; color: #718096; text-align: center; border-top: 1px solid #e2e8f0; padding-top: 16px; }
                        </style>
                    </head>
                    <body>
                        <div class="container">
                            <div class="header">
                                <h1 class="title">Password Recovery Request</h1>
                            </div>
                            <div class="content">
                                <p>Hello <strong>%s</strong>,</p>
                                <p>We received a request to reset the password for your JouleTracker account. Click the button below to choose a new password:</p>
                                <div class="button-container">
                                    <a href="%s" class="button" target="_blank">Reset Password</a>
                                </div>
                                <p>This password recovery link is single-use and will expire in <strong>%d minutes</strong>.</p>
                                <p>If you did not request a password reset, you can safely ignore this email and your password will remain unchanged.</p>
                            </div>
                            <div class="footer">
                                <p>&copy; %s JouleTracker Platform. All rights reserved.</p>
                            </div>
                        </div>
                    </body>
                    </html>
                    """.formatted(
                    escapedName,
                    escapedUrl,
                    validityMinutes,
                    currentYear
            );
        }

        return """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                    <meta charset="utf-8">
                    <title>Restablece tu contraseña de JouleTracker</title>
                    <style>
                        body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; background-color: #f4f6f8; margin: 0; padding: 24px; }
                        .container { max-width: 580px; margin: 0 auto; background: #ffffff; border-radius: 8px; padding: 32px; box-shadow: 0 2px 4px rgba(0,0,0,0.05); }
                        .header { text-align: center; margin-bottom: 24px; }
                        .title { color: #1a202c; font-size: 22px; font-weight: 700; }
                        .content { color: #4a5568; line-height: 1.6; font-size: 15px; }
                        .button-container { text-align: center; margin: 32px 0; }
                        .button { background-color: #0284c7; color: #ffffff !important; padding: 12px 28px; border-radius: 6px; text-decoration: none; font-weight: 600; display: inline-block; }
                        .footer { margin-top: 32px; font-size: 13px; color: #718096; text-align: center; border-top: 1px solid #e2e8f0; padding-top: 16px; }
                    </style>
                </head>
                <body>
                    <div class="container">
                        <div class="header">
                            <h1 class="title">Solicitud de recuperación de contraseña</h1>
                        </div>
                        <div class="content">
                            <p>Hola <strong>%s</strong>,</p>
                            <p>Recibimos una solicitud para restablecer la contraseña de tu cuenta de JouleTracker. Haz clic en el botón de abajo para elegir una nueva contraseña:</p>
                            <div class="button-container">
                                <a href="%s" class="button" target="_blank">Restablecer contraseña</a>
                            </div>
                            <p>Este enlace de recuperación de contraseña es de un solo uso y expirará en <strong>%d minutos</strong>.</p>
                            <p>Si no solicitaste restablecer tu contraseña, puedes ignorar este correo de forma segura y tu contraseña permanecerá sin cambios.</p>
                        </div>
                        <div class="footer">
                            <p>&copy; %s JouleTracker Platform. Todos los derechos reservados.</p>
                        </div>
                    </div>
                </body>
                </html>
                """.formatted(
                escapedName,
                escapedUrl,
                validityMinutes,
                currentYear
        );
    }

    private String buildVerificationTextContent(
            String recipientName,
            String verificationUrl) {

        return """
                Hello %s,

                Thank you for registering on JouleTracker Platform. To activate your account, please verify your email address using the link below:

                %s

                This verification link is single-use and will expire in %d hours.
                If you did not create an account on JouleTracker, you can safely ignore this email.
                """.formatted(
                recipientName,
                verificationUrl,
                verificationTokenProperties.getValidityHours()
        );
    }

    private String buildPasswordResetTextContent(
            String recipientName,
            String resetUrl,
            boolean useEnglish) {

        int validityMinutes = passwordResetTokenProperties.getValidityMinutes();

        if (useEnglish) {
            return """
                    Hello %s,

                    We received a request to reset the password for your JouleTracker account. Use the link below to choose a new password:

                    %s

                    This password recovery link is single-use and will expire in %d minutes.
                    If you did not request a password reset, you can safely ignore this email and your password will remain unchanged.
                    """.formatted(
                    recipientName,
                    resetUrl,
                    validityMinutes
            );
        }

        return """
                Hola %s,

                Recibimos una solicitud para restablecer la contraseña de tu cuenta de JouleTracker. Usa el siguiente enlace para elegir una nueva contraseña:

                %s

                Este enlace de recuperación de contraseña es de un solo uso y expirará en %d minutos.
                Si no solicitaste restablecer tu contraseña, puedes ignorar este correo de forma segura y tu contraseña permanecerá sin cambios.
                """.formatted(
                recipientName,
                resetUrl,
                validityMinutes
        );
    }

    private String buildCriticalAlertTextContent(
            String recipientName,
            String alertTitle,
            String alertDescription,
            String sensorName,
            String businessAreaName) {

        return """
                JOULETRACKER | ALERTA CRÍTICA: %s

                Hola %s,

                Se ha detectado una condición crítica de consumo energético.
                - Sensor: %s
                - Área: %s
                - Detalle: %s

                Revisa las mediciones y los límites configurados en JouleTracker.
                """.formatted(
                alertTitle,
                recipientName,
                sensorName,
                businessAreaName,
                alertDescription
        );
    }
}
