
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
 * Request body to register a new physical business area.
 *
 * US-32: Supports shared notification recipients.
 */
@Schema(description = "Request body to create a business area")
public record CreateBusinessAreaResource(

        @NotBlank(message = "Business area name must not be blank")
        @Size(max = 100)
        @Schema(
                description = "Name of the physical business area",
                example = "Almacén Principal"
        )
        String name,

        @Schema(
                description = "Floor or level of the physical zone",
                example = "Piso 1"
        )
        String floor,

        @Size(max = 255)
        @Schema(
                description = "Optional description of the business area",
                example = "Área destinada al almacenamiento de insumos y mercadería"
        )
        String description,

        @Schema(
                description = "Material icon identifier for UI rendering",
                example = "storefront"
        )
        String icon,

        @Schema(
                description = "Owner user identifier",
                example = "1"
        )
        Long userId,

        @JsonAlias({"criticalAlertRecipients", "alertRecipients"})
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        @Schema(
                description = "Shared critical alert recipient email addresses (array or comma/semicolon/newline-separated string)",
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

        public CreateBusinessAreaResource {
                notificationRecipients = parseRecipients(notificationRecipients);
        }

        private static List<String> parseRecipients(List<String> raw) {
                if (raw == null || raw.isEmpty()) {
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
         * Maintains compatibility with existing resource constructors.
         */
        public CreateBusinessAreaResource(
                String name,
                String floor,
                String description,
                String icon,
                Long userId) {

                this(
                        name,
                        floor,
                        description,
                        icon,
                        userId,
                        List.of()
                );
        }
}
