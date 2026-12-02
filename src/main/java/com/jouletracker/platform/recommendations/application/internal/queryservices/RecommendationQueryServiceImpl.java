package com.jouletracker.platform.recommendations.application.internal.queryservices;

import com.jouletracker.platform.recommendations.application.internal.services.DynamicRecommendationGeneratorService;
import com.jouletracker.platform.recommendations.application.queryservices.RecommendationQueryService;
import com.jouletracker.platform.recommendations.domain.model.aggregates.Recommendation;
import com.jouletracker.platform.recommendations.domain.model.queries.GetRecommendationsByUserIdQuery;
import com.jouletracker.platform.recommendations.domain.repositories.RecommendationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class RecommendationQueryServiceImpl implements RecommendationQueryService {
    private final RecommendationRepository recommendationRepository;
    private final DynamicRecommendationGeneratorService dynamicRecommendationGeneratorService;

    @Autowired
    public RecommendationQueryServiceImpl(
            RecommendationRepository recommendationRepository,
            DynamicRecommendationGeneratorService dynamicRecommendationGeneratorService) {
        this.recommendationRepository = recommendationRepository;
        this.dynamicRecommendationGeneratorService = dynamicRecommendationGeneratorService;
    }

    public RecommendationQueryServiceImpl(RecommendationRepository recommendationRepository) {
        this(recommendationRepository, null);
    }

    @Override
    @Transactional
    public List<Recommendation> handle(GetRecommendationsByUserIdQuery query) {
        if (query == null || query.userId() == null) {
            return List.of();
        }
        List<Recommendation> existing = recommendationRepository.findAllByUserId(query.userId());
        if (dynamicRecommendationGeneratorService == null) {
            return existing;
        }

        List<Recommendation> generated = dynamicRecommendationGeneratorService
                .generateMissingRecommendations(query.userId(), existing);
        if (generated.isEmpty()) {
            return existing;
        }

        List<Recommendation> combined = new ArrayList<>(existing.size() + generated.size());
        combined.addAll(existing);
        combined.addAll(generated);
        combined.sort(Comparator.comparing(
                (Recommendation r) -> r.getEstimatedSavingKwh() != null ? r.getEstimatedSavingKwh() : 0.0
        ).reversed());
        return combined;
    }
}
