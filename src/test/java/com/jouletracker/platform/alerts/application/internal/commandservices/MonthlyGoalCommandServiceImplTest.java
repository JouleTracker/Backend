package com.jouletracker.platform.alerts.application.internal.commandservices;

import com.jouletracker.platform.alerts.domain.model.aggregates.MonthlyGoal;
import com.jouletracker.platform.alerts.domain.model.commands.CreateMonthlyGoalCommand;
import com.jouletracker.platform.alerts.domain.model.commands.DeleteMonthlyGoalCommand;
import com.jouletracker.platform.alerts.domain.model.commands.UpdateMonthlyGoalCommand;
import com.jouletracker.platform.alerts.domain.repositories.MonthlyGoalRepository;
import com.jouletracker.platform.shared.application.result.ApplicationError;
import com.jouletracker.platform.shared.application.result.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MonthlyGoalCommandServiceImplTest {

    private static final ZoneId LIMA_ZONE = ZoneId.of("America/Lima");
    private static final Clock FIXED_CLOCK = Clock.fixed(
            LocalDate.of(2026, 11, 15).atStartOfDay(LIMA_ZONE).toInstant(),
            LIMA_ZONE
    );

    @Mock
    private MonthlyGoalRepository monthlyGoalRepository;

    private MonthlyGoalCommandServiceImpl commandService;

    @BeforeEach
    void setUp() {
        commandService = new MonthlyGoalCommandServiceImpl(monthlyGoalRepository, FIXED_CLOCK);
    }

    @ParameterizedTest
    @ValueSource(doubles = {1.0, 250.5, 100_000.0})
    void createShouldSaveGoalWhenValidInCurrentMonth(double targetKwh) {
        when(monthlyGoalRepository.existsByUserIdAndYearAndMonth(1L, 2026, 11)).thenReturn(false);
        when(monthlyGoalRepository.save(any(MonthlyGoal.class))).thenAnswer(inv -> {
            MonthlyGoal g = inv.getArgument(0);
            g.setId(1L);
            return g;
        });

        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new CreateMonthlyGoalCommand(1L, targetKwh, 2026, 11)
        );

        assertTrue(result.isSuccess());
        MonthlyGoal saved = ((Result.Success<MonthlyGoal, ApplicationError>) result).value();
        assertEquals(1L, saved.getId());
        assertEquals(targetKwh, saved.getTargetKwh());
    }

    @Test
    void createShouldSaveGoalInFutureMonth() {
        when(monthlyGoalRepository.existsByUserIdAndYearAndMonth(1L, 2027, 1)).thenReturn(false);
        when(monthlyGoalRepository.save(any(MonthlyGoal.class))).thenAnswer(inv -> inv.getArgument(0));

        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new CreateMonthlyGoalCommand(1L, 300.0, 2027, 1)
        );

        assertTrue(result.isSuccess());
        MonthlyGoal saved = ((Result.Success<MonthlyGoal, ApplicationError>) result).value();
        assertEquals(2027, saved.getYear());
        assertEquals(1, saved.getMonth());
    }

    @Test
    void createShouldDefaultPeriodFromInjectedClock() {
        when(monthlyGoalRepository.existsByUserIdAndYearAndMonth(1L, 2026, 11)).thenReturn(false);
        when(monthlyGoalRepository.save(any(MonthlyGoal.class))).thenAnswer(inv -> inv.getArgument(0));

        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new CreateMonthlyGoalCommand(1L, 150.0, null, null)
        );

        assertTrue(result.isSuccess());
        MonthlyGoal saved = ((Result.Success<MonthlyGoal, ApplicationError>) result).value();
        assertEquals(2026, saved.getYear());
        assertEquals(11, saved.getMonth());
    }

    @Test
    void createShouldReturnConflictWhenGoalAlreadyExistsForMonth() {
        when(monthlyGoalRepository.existsByUserIdAndYearAndMonth(1L, 2026, 11)).thenReturn(true);

        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new CreateMonthlyGoalCommand(1L, 250.0, 2026, 11)
        );

        assertTrue(result.isFailure());
        ApplicationError error = ((Result.Failure<MonthlyGoal, ApplicationError>) result).error();
        assertEquals("MONTHLY_GOAL_CONFLICT", error.code());
        assertNotNull(error.details());
        assertFalse(error.details().isBlank());
        verify(monthlyGoalRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, 0.5, -5.0, 100_000.01, Double.NaN, Double.POSITIVE_INFINITY})
    void createShouldReturnValidationErrorWhenTargetKwhIsOutOfRange(double invalidTargetKwh) {
        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new CreateMonthlyGoalCommand(1L, invalidTargetKwh, 2026, 11)
        );

        assertValidationError(result, "targetKwh");
        verifyNoInteractions(monthlyGoalRepository);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 13})
    void createShouldReturnValidationErrorWhenMonthIsOutOfRange(int invalidMonth) {
        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new CreateMonthlyGoalCommand(1L, 250.0, 2026, invalidMonth)
        );

        assertValidationError(result, "month");
        verifyNoInteractions(monthlyGoalRepository);
    }

    @ParameterizedTest
    @ValueSource(ints = {1999, 2101})
    void createShouldReturnValidationErrorWhenYearIsOutOfRange(int invalidYear) {
        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new CreateMonthlyGoalCommand(1L, 250.0, invalidYear, 11)
        );

        assertValidationError(result, "year");
        verifyNoInteractions(monthlyGoalRepository);
    }

    @Test
    void createShouldReturnValidationErrorWhenPeriodIsInThePast() {
        Result<MonthlyGoal, ApplicationError> previousMonth = commandService.handle(
                new CreateMonthlyGoalCommand(1L, 250.0, 2026, 10)
        );
        assertValidationError(previousMonth, "period");

        Result<MonthlyGoal, ApplicationError> previousYear = commandService.handle(
                new CreateMonthlyGoalCommand(1L, 250.0, 2024, 1)
        );
        assertValidationError(previousYear, "period");

        verifyNoInteractions(monthlyGoalRepository);
    }

    @Test
    void updateShouldModifyTargetKwhWhenFoundInCurrentMonthWithoutFalseConflict() {
        MonthlyGoal existing = new MonthlyGoal(10L, 1L, 200.0, 2026, 11);
        when(monthlyGoalRepository.findById(10L)).thenReturn(Optional.of(existing));
        when(monthlyGoalRepository.save(any(MonthlyGoal.class))).thenAnswer(inv -> inv.getArgument(0));

        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new UpdateMonthlyGoalCommand(10L, 1L, 320.0, null, null)
        );

        assertTrue(result.isSuccess());
        MonthlyGoal updated = ((Result.Success<MonthlyGoal, ApplicationError>) result).value();
        assertEquals(320.0, updated.getTargetKwh());
        verify(monthlyGoalRepository, never()).existsByUserIdAndYearAndMonth(any(), any(), any());
    }

    @Test
    void updateShouldModifyTargetKwhInFutureMonth() {
        MonthlyGoal existing = new MonthlyGoal(10L, 1L, 200.0, 2027, 1);
        when(monthlyGoalRepository.findById(10L)).thenReturn(Optional.of(existing));
        when(monthlyGoalRepository.save(any(MonthlyGoal.class))).thenAnswer(inv -> inv.getArgument(0));

        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new UpdateMonthlyGoalCommand(10L, 1L, 410.0, null, null)
        );

        assertTrue(result.isSuccess());
        MonthlyGoal updated = ((Result.Success<MonthlyGoal, ApplicationError>) result).value();
        assertEquals(410.0, updated.getTargetKwh());
    }

    @Test
    void updateShouldMoveToAnotherFuturePeriodWhenNoConflictExists() {
        MonthlyGoal existing = new MonthlyGoal(10L, 1L, 200.0, 2026, 11);
        when(monthlyGoalRepository.findById(10L)).thenReturn(Optional.of(existing));
        when(monthlyGoalRepository.existsByUserIdAndYearAndMonth(1L, 2027, 2)).thenReturn(false);
        when(monthlyGoalRepository.save(any(MonthlyGoal.class))).thenAnswer(inv -> inv.getArgument(0));

        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new UpdateMonthlyGoalCommand(10L, 1L, 260.0, 2027, 2)
        );

        assertTrue(result.isSuccess());
        MonthlyGoal updated = ((Result.Success<MonthlyGoal, ApplicationError>) result).value();
        assertEquals(2027, updated.getYear());
        assertEquals(2, updated.getMonth());
        assertEquals(260.0, updated.getTargetKwh());
    }

    @Test
    void updateShouldReturnConflictWhenNewPeriodAlreadyExistsForUser() {
        MonthlyGoal existing = new MonthlyGoal(10L, 1L, 200.0, 2026, 11);
        when(monthlyGoalRepository.findById(10L)).thenReturn(Optional.of(existing));
        when(monthlyGoalRepository.existsByUserIdAndYearAndMonth(1L, 2026, 12)).thenReturn(true);

        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new UpdateMonthlyGoalCommand(10L, 1L, 260.0, 2026, 12)
        );

        assertTrue(result.isFailure());
        ApplicationError error = ((Result.Failure<MonthlyGoal, ApplicationError>) result).error();
        assertEquals("MONTHLY_GOAL_CONFLICT", error.code());
        assertNotNull(error.details());
        assertFalse(error.details().isBlank());
        verify(monthlyGoalRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, 0.5, -5.0, 100_000.01, Double.NaN, Double.POSITIVE_INFINITY})
    void updateShouldReturnValidationErrorWhenTargetKwhIsOutOfRange(double invalidTargetKwh) {
        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new UpdateMonthlyGoalCommand(10L, 1L, invalidTargetKwh, null, null)
        );

        assertValidationError(result, "targetKwh");
        verifyNoInteractions(monthlyGoalRepository);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 13})
    void updateShouldReturnValidationErrorWhenMonthIsOutOfRange(int invalidMonth) {
        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new UpdateMonthlyGoalCommand(10L, 1L, null, null, invalidMonth)
        );

        assertValidationError(result, "month");
        verifyNoInteractions(monthlyGoalRepository);
    }

    @ParameterizedTest
    @ValueSource(ints = {1999, 2101})
    void updateShouldReturnValidationErrorWhenYearIsOutOfRange(int invalidYear) {
        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new UpdateMonthlyGoalCommand(10L, 1L, null, invalidYear, null)
        );

        assertValidationError(result, "year");
        verifyNoInteractions(monthlyGoalRepository);
    }

    @Test
    void updateShouldRejectPartialMonthChangeResultingInPastPeriod() {
        MonthlyGoal existing = new MonthlyGoal(10L, 1L, 200.0, 2026, 11);
        when(monthlyGoalRepository.findById(10L)).thenReturn(Optional.of(existing));

        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new UpdateMonthlyGoalCommand(10L, 1L, null, null, 10)
        );

        assertValidationError(result, "period");
        verify(monthlyGoalRepository, never()).save(any());
    }

    @Test
    void updateShouldRejectPartialYearChangeResultingInPastPeriod() {
        MonthlyGoal existing = new MonthlyGoal(10L, 1L, 200.0, 2026, 12);
        when(monthlyGoalRepository.findById(10L)).thenReturn(Optional.of(existing));

        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new UpdateMonthlyGoalCommand(10L, 1L, null, 2025, null)
        );

        assertValidationError(result, "period");
        verify(monthlyGoalRepository, never()).save(any());
    }

    @Test
    void updateShouldRejectPartialTargetKwhUpdateOnHistoricalGoal() {
        MonthlyGoal historical = new MonthlyGoal(10L, 1L, 200.0, 2026, 8);
        when(monthlyGoalRepository.findById(10L)).thenReturn(Optional.of(historical));

        Result<MonthlyGoal, ApplicationError> result = commandService.handle(
                new UpdateMonthlyGoalCommand(10L, 1L, 300.0, null, null)
        );

        assertValidationError(result, "period");
        verify(monthlyGoalRepository, never()).save(any());
    }

    @Test
    void deleteShouldRemoveGoalWhenFound() {
        MonthlyGoal existing = new MonthlyGoal(10L, 1L, 200.0, 2026, 11);
        when(monthlyGoalRepository.findById(10L)).thenReturn(Optional.of(existing));

        Result<Void, ApplicationError> result = commandService.handle(new DeleteMonthlyGoalCommand(10L, 1L));

        assertTrue(result.isSuccess());
        verify(monthlyGoalRepository).deleteById(10L);
    }

    @Test
    void deleteShouldReturnNotFoundWhenMissing() {
        when(monthlyGoalRepository.findById(999L)).thenReturn(Optional.empty());

        Result<Void, ApplicationError> result = commandService.handle(new DeleteMonthlyGoalCommand(999L, 1L));

        assertTrue(result.isFailure());
        ApplicationError error = ((Result.Failure<Void, ApplicationError>) result).error();
        assertEquals("MONTHLY_GOAL_NOT_FOUND", error.code());
    }

    private void assertValidationError(Result<MonthlyGoal, ApplicationError> result, String expectedField) {
        assertTrue(result.isFailure());
        ApplicationError error = ((Result.Failure<MonthlyGoal, ApplicationError>) result).error();
        assertEquals("VALIDATION_ERROR", error.code());
        assertEquals(expectedField, error.field());
        assertNotNull(error.details());
        assertFalse(error.details().isBlank());
    }
}