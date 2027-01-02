package com.jouletracker.platform.alerts.domain.model.aggregates;

import com.jouletracker.platform.alerts.domain.model.commands.CreateMonthlyGoalCommand;
import com.jouletracker.platform.shared.domain.model.aggregates.AbstractDomainAggregateRoot;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Objects;

/**
 * Aggregate Root representing a user's monthly energy consumption goal in kWh (US-28).
 */
@Getter
@Setter
public class MonthlyGoal extends AbstractDomainAggregateRoot<MonthlyGoal> {

    public static final double MIN_TARGET_KWH = 1.0;
    public static final double MAX_TARGET_KWH = 100_000.0;
    public static final int MIN_YEAR = 2000;
    public static final int MAX_YEAR = 2100;
    public static final int MIN_MONTH = 1;
    public static final int MAX_MONTH = 12;

    private Long id;
    private Long userId;
    private Double targetKwh;
    private Integer year;
    private Integer month;

    public MonthlyGoal() {
        LocalDate now = LocalDate.now();
        this.year = now.getYear();
        this.month = now.getMonthValue();
        this.targetKwh = 0.0;
    }

    /**
     * Reconstitution constructor used when loading persisted goals (including historical periods).
     */
    public MonthlyGoal(Long id, Long userId, Double targetKwh, Integer year, Integer month) {
        this.id = id;
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        if (targetKwh == null || !Double.isFinite(targetKwh) || targetKwh <= 0) {
            throw new IllegalArgumentException("targetKwh must be a finite number greater than zero");
        }
        int resolvedYear = year != null ? year : LocalDate.now().getYear();
        int resolvedMonth = month != null ? month : LocalDate.now().getMonthValue();
        validateYearAndMonth(resolvedYear, resolvedMonth);
        this.targetKwh = targetKwh;
        this.year = resolvedYear;
        this.month = resolvedMonth;
    }

    public MonthlyGoal(CreateMonthlyGoalCommand command) {
        this(null, command.userId(), command.targetKwh(), command.year(), command.month());
    }

    /**
     * Factory enforcing full business invariants for creating a new monthly goal.
     */
    public static MonthlyGoal create(Long userId, Double targetKwh, int year, int month, YearMonth currentPeriod) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(currentPeriod, "currentPeriod must not be null");
        validateTargetKwh(targetKwh);
        validateYearAndMonth(year, month);
        validateNotPastPeriod(year, month, currentPeriod);
        return new MonthlyGoal(null, userId, targetKwh, year, month);
    }

    public void updateGoal(Double targetKwh, Integer year, Integer month) {
        updateGoal(targetKwh, year, month, YearMonth.now());
    }

    /**
     * Updates target kWh and/or period atomically after validating invariants against {@code currentPeriod}.
     */
    public void updateGoal(Double targetKwh, Integer year, Integer month, YearMonth currentPeriod) {
        Objects.requireNonNull(currentPeriod, "currentPeriod must not be null");
        if (targetKwh != null) {
            validateTargetKwh(targetKwh);
        }
        int effectiveYear = year != null ? year : this.year;
        int effectiveMonth = month != null ? month : this.month;
        validateYearAndMonth(effectiveYear, effectiveMonth);
        validateNotPastPeriod(effectiveYear, effectiveMonth, currentPeriod);

        if (targetKwh != null) {
            this.targetKwh = targetKwh;
        }
        this.year = effectiveYear;
        this.month = effectiveMonth;
    }

    private static void validateTargetKwh(Double targetKwh) {
        if (targetKwh == null || !Double.isFinite(targetKwh)
                || targetKwh < MIN_TARGET_KWH || targetKwh > MAX_TARGET_KWH) {
            throw new IllegalArgumentException(
                    "targetKwh must be a finite number between %.0f and %.0f".formatted(MIN_TARGET_KWH, MAX_TARGET_KWH)
            );
        }
    }

    private static void validateYearAndMonth(int year, int month) {
        if (year < MIN_YEAR || year > MAX_YEAR) {
            throw new IllegalArgumentException("year must be between %d and %d".formatted(MIN_YEAR, MAX_YEAR));
        }
        if (month < MIN_MONTH || month > MAX_MONTH) {
            throw new IllegalArgumentException("month must be between %d and %d".formatted(MIN_MONTH, MAX_MONTH));
        }
    }

    private static void validateNotPastPeriod(int year, int month, YearMonth currentPeriod) {
        YearMonth period = YearMonth.of(year, month);
        if (period.isBefore(currentPeriod)) {
            throw new IllegalArgumentException(
                    "period %s cannot be earlier than current period %s".formatted(period, currentPeriod)
            );
        }
    }
}