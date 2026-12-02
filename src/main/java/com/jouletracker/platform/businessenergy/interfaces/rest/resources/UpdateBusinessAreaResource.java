
package com.jouletracker.platform.businessenergy.interfaces.rest.resources;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Request body to update an existing business area
 * (US-31 Escenario 3).
 *
 * US-32: Supports updating shared notification recipients.
 */
@Schema(description = "Request body to partially update a business area")
public record UpdateBusinessAreaResource(

        @Size(max = 100)
        @Schema(
                description = "Updated name of the physical business area",
                example = "Almacén Central y Despacho"
        )
        String name,

        @Schema(
                description = "Updated floor or level",
                example = "Piso 2"
        )
        String floor,

        @Size(max = 255)
        @Schema(
                description = "Updated description",
                example = "Zona ampliada para almacenamiento y distribución"
        )
        String description,

        @Schema(
                description = "Updated Material icon identifier",
                example = "inventory_2"
        )
        String icon,

        @JsonAlias({"criticalAlertRecipients", "alertRecipients"})
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        @Schema(
                description = "Updated shared critical alert recipients (array or comma/semicolon/newline-separated string). "
                        + "Null preserves existing recipients. "
                        + "An empty list or empty string removes all recipients.",
                example = "[\"admin@example.com\", \"supervisor@example.com\"]"
        )
        List<
                @NotBlank(message = "Recipient email must not be blank")
                @Email(message = "Invalid notification recipient email")
                @Size(max = 254)
                        String
                > notificationRecipients

) {

        private static final Pattern RECIPIENT_DELIMITERS = Pattern.compile("[,;\\r\\n]+");

        public UpdateBusinessAreaResource {
                notificationRecipients = parseRecipients(notificationRecipients);
        }

        private static List<String> parseRecipients(List<String> raw) {
                if (raw == null) {
                        return null;
                }
                if (raw.isEmpty()) {
                        return List.of();
                }
                List<String> parsed = new ArrayList<>();
                for (String entry : raw) {
                        if (entry == null) {
                                continue;
                        }
                        if (entry.isBlank()) {
                                if (raw.size() > 1) {
                                        parsed.add(entry);
                                }
                                continue;
                        }
                        for (String token : RECIPIENT_DELIMITERS.split(entry)) {
                                String trimmed = token.trim();
                                if (!trimmed.isEmpty()) {
                                        parsed.add(trimmed);
                                }
                        }
                }
                return List.copyOf(parsed);
        }

        /**
         * Maintains compatibility with existing update resources.
         */
        public UpdateBusinessAreaResource(
                String name,
                String floor,
                String description,
                String icon) {

                this(
                        name,
                        floor,
                        description,
                        icon,
                        null
                );
        }
}
