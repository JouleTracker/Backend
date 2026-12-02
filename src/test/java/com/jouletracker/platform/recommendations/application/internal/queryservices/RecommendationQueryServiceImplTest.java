package com.jouletracker.platform.recommendations.application.internal.queryservices;

import com.jouletracker.platform.recommendations.application.internal.services.DynamicRecommendationGeneratorService;
import com.jouletracker.platform.recommendations.domain.model.aggregates.Recommendation;
import com.jouletracker.platform.recommendations.domain.model.queries.GetRecommendationsByUserIdQuery;
import com.jouletracker.platform.recommendations.domain.repositories.RecommendationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecommendationQueryServiceImplTest {

    @Mock
    private RecommendationRepository recommendationRepository;

    @InjectMocks
    private RecommendationQueryServiceImpl queryService;

    @Test
    void handleShouldReturnUserRecommendations() {
        Recommendation rec = new Recommendation(
                1L, 1L, "Switch to LED", "Replace halogen bulbs", 8.0, 5.6, "Lighting", false, LocalDateTime.now()
        );
        when(recommendationRepository.findAllByUserId(1L)).thenReturn(List.of(rec));

        List<Recommendation> results = queryService.handle(new GetRecommendationsByUserIdQuery(1L));

        assertEquals(1, results.size());
        assertEquals("Switch to LED", results.getFirst().getTitle());
    }

    @Test
    void handleShouldReturnEmptyListWhenUserIdIsNull() {
        List<Recommendation> results = queryService.handle(new GetRecommendationsByUserIdQuery(null));

        assertTrue(results.isEmpty());
        verifyNoInteractions(recommendationRepository);
    }

    @Test
    void handleShouldGenerateDynamicRecommendationsWhenStoredListIsEmpty() {
        DynamicRecommendationGeneratorService generator = org.mockito.Mockito.mock(DynamicRecommendationGeneratorService.class);
        RecommendationQueryServiceImpl serviceWithGenerator =
                new RecommendationQueryServiceImpl(recommendationRepository, generator);

        Recommendation generated = new Recommendation(
                10L, 2L, "Optimiza la climatización de Aire Acondicionado Local",
                "Ajusta a 24 °C", 60.0, 42.0, "Climatización", false, LocalDateTime.now()
        );
        when(recommendationRepository.findAllByUserId(2L)).thenReturn(List.of());
        when(generator.generateMissingRecommendations(2L, List.of())).thenReturn(List.of(generated));

        List<Recommendation> results = serviceWithGenerator.handle(new GetRecommendationsByUserIdQuery(2L));

        assertEquals(1, results.size());
        assertEquals("Climatización", results.getFirst().getCategory());
        assertEquals(60.0, results.getFirst().getEstimatedSavingKwh());
    }
}
