package com.jouletracker.platform.billing.infrastructure.persistence.jpa;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;

/**
 * Ensures existing PostgreSQL {@code subscriptions} tables allow nullable {@code plan} values
 * and the {@code NONE} lifecycle status (Hibernate {@code ddl-auto=update} does not drop existing
 * {@code NOT NULL} or update enum {@code CHECK} constraints on pre-existing PostgreSQL tables).
 */
@Component
public class SubscriptionSchemaCompatibilityInitializer {

    private static final Logger LOGGER = LoggerFactory.getLogger(SubscriptionSchemaCompatibilityInitializer.class);

    private final DataSource dataSource;

    public SubscriptionSchemaCompatibilityInitializer(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public void alignPostgreSqlSubscriptionsConstraints() {
        try (Connection connection = dataSource.getConnection()) {
            String productName = connection.getMetaData().getDatabaseProductName();
            if (productName == null || !productName.toLowerCase().contains("postgresql")) {
                return;
            }
            try (Statement statement = connection.createStatement()) {
                statement.execute("ALTER TABLE IF EXISTS subscriptions ALTER COLUMN plan DROP NOT NULL");
                statement.execute("ALTER TABLE IF EXISTS subscriptions DROP CONSTRAINT IF EXISTS subscriptions_status_check");
                statement.execute(
                        "ALTER TABLE IF EXISTS subscriptions ADD CONSTRAINT subscriptions_status_check " +
                                "CHECK (status IN ('NONE', 'ACTIVE', 'PENDING_PAYMENT', 'CANCELED'))"
                );
                LOGGER.info("Verified PostgreSQL subscriptions schema supports nullable plan and NONE status.");
            }
        } catch (Exception ex) {
            LOGGER.warn("Could not align PostgreSQL subscriptions constraints (table may not exist yet): {}", ex.getMessage());
        }
    }
}
