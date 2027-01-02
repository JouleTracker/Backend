package com.jouletracker.platform.alerts.domain.model.aggregates;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("MonthlyGoal Domain Aggregate Tests")
class MonthlyGoalTest {

    private static final YearMonth CURRENT_PERIOD = YearMonth.of(2026, 11);

    @ParameterizedTest
    @ValueSource(doubles = {1.0, 250.5, 100_000.0})
    @DisplayName("Should create MonthlyGoal with valid targetKwh in current period")
    void shouldCreateWithValidTargetKwhInCurrentPeriod(double targetKwh) {
        MonthlyGoal goal = MonthlyGoal.create(1L, targetKwh, 2026, 11, CURRENT_PERIOD);

        assertNull(goal.getId());
        assertEquals(1L, goal.getUserId());
        assertEquals(targetKwh, goal.getTargetKwh());
        assertEquals(2026, goal.getYear());
        assertEquals(11, goal.getMonth());
    }

    @Test
    @DisplayName("Should create MonthlyGoal in future period at upper boundary")
    void shouldCreateInFuturePeriod() {
        MonthlyGoal goal = MonthlyGoal.create(1L, 100_000.0, 2027, 1, CURRENT_PERIOD);

        assertEquals(100_000.0, goal.getTargetKwh());
        assertEquals(2027, goal.getYear());
        assertEquals(1, goal.getMonth());
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, 0.5, -10.0, 100_000.01, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    @DisplayName("Should reject invalid targetKwh on create")
    void shouldRejectInvalidTargetKwhOnCreate(double invalidTargetKwh) {
        assertThrows(
                IllegalArgumentException.class,
                () -> MonthlyGoal.create(1L, invalidTargetKwh, 2026, 11, CURRENT_PERIOD)
        );
    }

    @Test
    @DisplayName("Should reject null targetKwh on create")
    void shouldRejectNullTargetKwhOnCreate() {
        assertThrows(
                IllegalArgumentException.class,
                () -> MonthlyGoal.create(1L, null, 2026, 11, CURRENT_PERIOD)
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 13})
    @DisplayName("Should reject out-of-range month on create")
    void shouldRejectInvalidMonthOnCreate(int invalidMonth) {
        assertThrows(
                IllegalArgumentException.class,
                () -> MonthlyGoal.create(1L, 250.0, 2026, invalidMonth, CURRENT_PERIOD)
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {1999, 2101})
    @DisplayName("Should reject out-of-range year on create")
    void shouldRejectInvalidYearOnCreate(int invalidYear) {
        assertThrows(
                IllegalArgumentException.class,
                () -> MonthlyGoal.create(1L, 250.0, invalidYear, 11, CURRENT_PERIOD)
        );
    }

    @Test
    @DisplayName("Should reject past period on create")
    void shouldRejectPastPeriodOnCreate() {
        assertThrows(
                IllegalArgumentException.class,
                () -> MonthlyGoal.create(1L, 250.0, 2026, 10, CURRENT_PERIOD)
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> MonthlyGoal.create(1L, 250.0, 2025, 12, CURRENT_PERIOD)
        );
    }

    @Test
    @DisplayName("Reconstitution constructor should allow historical period from persistence")
    void shouldAllowHistoricalPeriodOnReconstitution() {
        MonthlyGoal goal = new MonthlyGoal(5L, 1L, 180.0, 2024, 5);

        assertEquals(5L, goal.getId());
        assertEquals(180.0, goal.getTargetKwh());
        assertEquals(2024, goal.getYear());
        assertEquals(5, goal.getMonth());
    }

    @Test
    @DisplayName("Reconstitution constructor should still reject non-finite or non-positive targetKwh and invalid year/month")
    void shouldValidateBasicInvariantsOnReconstitution() {
        assertThrows(IllegalArgumentException.class, () -> new MonthlyGoal(5L, 1L, Double.NaN, 2024, 5));
        assertThrows(IllegalArgumentException.class, () -> new MonthlyGoal(5L, 1L, 0.0, 2024, 5));
        assertThrows(IllegalArgumentException.class, () -> new MonthlyGoal(5L, 1L, 180.0, 1999, 5));
        assertThrows(IllegalArgumentException.class, () -> new MonthlyGoal(5L, 1L, 180.0, 2101, 5));
        assertThrows(IllegalArgumentException.class, () -> new MonthlyGoal(5L, 1L, 180.0, 2024, 0));
        assertThrows(IllegalArgumentException.class, () -> new MonthlyGoal(5L, 1L, 180.0, 2024, 13));
    }

    @Test
    @DisplayName("updateGoal should update targetKwh and future period when valid")
    void shouldUpdateGoalWhenValid() {
        MonthlyGoal goal = new MonthlyGoal(1L, 1L, 200.0, 2026, 11);

        goal.updateGoal(350.5, 2027, 2, CURRENT_PERIOD);

        assertEquals(350.5, goal.getTargetKwh());
        assertEquals(2027, goal.getYear());
        assertEquals(2, goal.getMonth());
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.5, 100_000.01, Double.NaN, Double.POSITIVE_INFINITY})
    @DisplayName("updateGoal should reject invalid targetKwh without mutating state")
    void shouldRejectInvalidTargetKwhWithoutMutating(double invalidTargetKwh) {
        MonthlyGoal goal = new MonthlyGoal(1L, 1L, 200.0, 2026, 11);

        assertThrows(
                IllegalArgumentException.class,
                () -> goal.updateGoal(invalidTargetKwh, 2027, 1, CURRENT_PERIOD)
        );

        assertEquals(200.0, goal.getTargetKwh());
        assertEquals(2026, goal.getYear());
        assertEquals(11, goal.getMonth());
    }

    @Test
    @DisplayName("updateGoal should reject invalid year or month without mutating state")
    void shouldRejectInvalidYearOrMonthWithoutMutating() {
        MonthlyGoal goal = new MonthlyGoal(1L, 1L, 200.0, 2026, 11);

        assertThrows(IllegalArgumentException.class, () -> goal.updateGoal(300.0, 1999, null, CURRENT_PERIOD));
        assertThrows(IllegalArgumentException.class, () -> goal.updateGoal(300.0, 2101, null, CURRENT_PERIOD));
        assertThrows(IllegalArgumentException.class, () -> goal.updateGoal(300.0, null, 0, CURRENT_PERIOD));
        assertThrows(IllegalArgumentException.class, () -> goal.updateGoal(300.0, null, 13, CURRENT_PERIOD));

        assertEquals(200.0, goal.getTargetKwh());
        assertEquals(2026, goal.getYear());
        assertEquals(11, goal.getMonth());
    }

    @Test
    @DisplayName("updateGoal should reject effective past period on partial updates without mutating state")
    void shouldRejectEffectivePastPeriodOnPartialUpdates() {
        MonthlyGoal historical = new MonthlyGoal(1L, 1L, 200.0, 2026, 8);
        assertThrows(
                IllegalArgumentException.class,
                () -> historical.updateGoal(300.0, null, null, CURRENT_PERIOD)
        );
        assertEquals(200.0, historical.getTargetKwh());

        MonthlyGoal current = new MonthlyGoal(2L, 1L, 200.0, 2026, 11);
        assertThrows(
                IllegalArgumentException.class,
                () -> current.updateGoal(300.0, null, 10, CURRENT_PERIOD)
        );
        assertEquals(200.0, current.getTargetKwh());
        assertEquals(11, current.getMonth());

        MonthlyGoal december = new MonthlyGoal(3L, 1L, 200.0, 2026, 12);
        assertThrows(
                IllegalArgumentException.class,
                () -> december.updateGoal(300.0, 2025, null, CURRENT_PERIOD)
        );
        assertEquals(200.0, december.getTargetKwh());
        assertEquals(2026, december.getYear());
    }
}
