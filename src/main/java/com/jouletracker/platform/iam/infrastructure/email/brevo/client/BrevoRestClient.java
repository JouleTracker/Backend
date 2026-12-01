package com.jouletracker.platform.iam.infrastructure.email.brevo.client;

import com.jouletracker.platform.iam.infrastructure.email.brevo.BrevoProperties;
import org.jspecify.annotations.NullMarked;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * HTTP client communicating with the Brevo v3 Transactional Email REST endpoint.
 *
 * <p>Built using Spring's {@link RestClient} backed by Java 21's {@link HttpClient}
 * (HTTP/2 with persistent connection pooling and virtual threads) to avoid repeated
 * TLS handshakes and carrier thread pinning.</p>
 */
@Component
@NullMarked
public class BrevoRestClient {

    private static final Logger LOGGER = LoggerFactory.getLogger(BrevoRestClient.class);
    private static final int MAX_LOGGED_RESPONSE_LENGTH = 500;

    private final BrevoProperties properties;
    private final RestClient restClient;

    @Autowired
    public BrevoRestClient(BrevoProperties properties) {
        this.properties = properties;
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_2)
                .connectTimeout(Duration.ofSeconds(properties.getConnectTimeoutSeconds()))
                .executor(Executors.newVirtualThreadPerTaskExecutor())
                .build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(properties.getReadTimeoutSeconds()));
        this.restClient = RestClient.builder()
                .baseUrl(properties.getApiUrl())
                .requestFactory(requestFactory)
                .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    BrevoRestClient(BrevoProperties properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
    }

    /**
     * Dispatches a transactional email to Brevo.
     *
     * @param request the structured Brevo email payload
     */
    public void sendTransactionalEmail(BrevoSendSmtpEmailRequest request) {
        String senderEmail = request.sender() != null ? request.sender().email() : properties.getSenderEmail();
        String apiUrl = properties.getApiUrl();

        if (properties.hasMissingApiKey()) {
            LOGGER.error(
                    "Envío de correo por Brevo abortado: BREVO_API_KEY no está configurada o está vacía (endpoint={}, remitente={}).",
                    apiUrl, senderEmail
            );
            throw new IllegalStateException("La clave API de Brevo (BREVO_API_KEY) no está configurada");
        }

        if (properties.hasPlaceholderApiKey()) {
            LOGGER.warn(
                    "BREVO_API_KEY parece contener un valor de marcador de posición (placeholder); verifique la configuración antes de enviar correos vía {} (remitente={}).",
                    apiUrl, senderEmail
            );
        }

        long startedAtNanos = System.nanoTime();
        try {
            ResponseEntity<Void> response = restClient.post()
                    .header("api-key", properties.getApiKey())
                    .body(request)
                    .retrieve()
                    .toBodilessEntity();

            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAtNanos);

            if (!response.getStatusCode().is2xxSuccessful()) {
                LOGGER.error(
                        "La API de Brevo devolvió un estado HTTP no exitoso: {} en {} ms (endpoint={}, remitente={}).",
                        response.getStatusCode().value(), elapsedMs, apiUrl, senderEmail
                );
                throw new IllegalStateException(
                        "Error al enviar correo transaccional vía Brevo: estado HTTP " + response.getStatusCode().value()
                );
            }

            LOGGER.info(
                    "La API de Brevo aceptó el correo transaccional con estado HTTP {} en {} ms (remitente={}).",
                    response.getStatusCode().value(), elapsedMs, senderEmail
            );
        } catch (RestClientResponseException ex) {
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAtNanos);
            String responseBody = sanitizeResponseBody(ex.getResponseBodyAsString());
            LOGGER.error(
                    "La API de Brevo rechazó el envío con estado HTTP {} en {} ms (endpoint={}, remitente={}, detalle='{}').",
                    ex.getStatusCode().value(), elapsedMs, apiUrl, senderEmail, responseBody
            );
            throw new IllegalStateException(
                    "Error al enviar correo transaccional vía Brevo: HTTP " + ex.getStatusCode().value(), ex
            );
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAtNanos);
            LOGGER.error(
                    "Error inesperado al conectar con la API de Brevo tras {} ms (endpoint={}, remitente={}, causa={}: {}).",
                    elapsedMs, apiUrl, senderEmail, ex.getClass().getSimpleName(), ex.getMessage(), ex
            );
            throw new IllegalStateException("Error inesperado de conexión durante el envío de correo vía Brevo", ex);
        }
    }

    private static String sanitizeResponseBody(String body) {
        if (body == null || body.isBlank()) {
            return "(sin cuerpo de respuesta)";
        }
        String singleLine = body.replaceAll("[\\r\\n]+", " ").trim();
        if (singleLine.length() > MAX_LOGGED_RESPONSE_LENGTH) {
            return singleLine.substring(0, MAX_LOGGED_RESPONSE_LENGTH) + "...";
        }
        return singleLine;
    }
}
