package com.jouletracker.platform.recommendations.interfaces.rest.transform;

import com.jouletracker.platform.recommendations.domain.model.aggregates.Recommendation;
import com.jouletracker.platform.recommendations.interfaces.rest.resources.RecommendationResource;

public final class RecommendationResourceAssembler {

    private static final double DEFAULT_TARIFF_PEN_PER_KWH = 0.70;
    private static final double CO2_KG_PER_KWH = 0.45;

    private RecommendationResourceAssembler() {
    }

    public static RecommendationResource toResourceFromEntity(Recommendation entity) {
        if (entity == null) {
            return null;
        }
        double savingKwh = entity.getEstimatedSavingKwh() != null ? Math.max(0.0, entity.getEstimatedSavingKwh()) : 0.0;
        Double savingAmount = entity.getEstimatedSavingAmount() != null
                ? entity.getEstimatedSavingAmount()
                : round2(savingKwh * DEFAULT_TARIFF_PEN_PER_KWH);
        double co2AvoidedKg = round2(savingKwh * CO2_KG_PER_KWH);
        String impactLevel = resolveImpactLevel(savingKwh);
        String priority = resolvePriority(savingKwh);

        return new RecommendationResource(
                entity.getId(),
                entity.getUserId(),
                entity.getTitle(),
                entity.getDescription(),
                entity.getEstimatedSavingKwh(),
                savingAmount,
                co2AvoidedKg,
                impactLevel,
                priority,
                entity.getCategory(),
                entity.isCompleted(),
                entity.getCreatedAt()
        );
    }

    private static String resolveImpactLevel(double savingKwh) {
        if (savingKwh >= 35.0) {
            return "ALTO";
        }
        if (savingKwh >= 15.0) {
            return "MEDIO";
        }
        return "BAJO";
    }

    private static String resolvePriority(double savingKwh) {
        if (savingKwh >= 35.0) {
            return "Alta";
        }
        if (savingKwh >= 15.0) {
            return "Media";
        }
        return "Baja";
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
