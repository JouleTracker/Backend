package com.jouletracker.platform.alerts.application.internal.commandservices;

import com.jouletracker.platform.alerts.application.commandservices.MonthlyGoalCommandService;
import com.jouletracker.platform.alerts.domain.model.aggregates.MonthlyGoal;
import com.jouletracker.platform.alerts.domain.model.commands.CreateMonthlyGoalCommand;
import com.jouletracker.platform.alerts.domain.model.commands.DeleteMonthlyGoalCommand;
import com.jouletracker.platform.alerts.domain.model.commands.UpdateMonthlyGoalCommand;
import com.jouletracker.platform.alerts.domain.repositories.MonthlyGoalRepository;
import com.jouletracker.platform.shared.application.result.ApplicationError;
import com.jouletracker.platform.shared.application.result.Result;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.YearMonth;

/**
 * Application service implementation for monthly consumption goal CRUD commands (US-28).
 */
@Service
@Transactional
public class MonthlyGoalCommandServiceImpl implements MonthlyGoalCommandService {

    private static final String TARGET_KWH_RANGE_MESSAGE =
            "La meta mensual debe estar entre 1 y 100,000 kWh.";
    private static final String YEAR_RANGE_MESSAGE =
            "El año debe estar entre 2000 y 2100.";
    private static final String MONTH_RANGE_MESSAGE =
            "El mes debe estar entre 1 y 12.";

    private final MonthlyGoalRepository monthlyGoalRepository;
    private final Clock clock;

    public MonthlyGoalCommandServiceImpl(MonthlyGoalRepository monthlyGoalRepository, Clock clock) {
        this.monthlyGoalRepository = monthlyGoalRepository;
        this.clock = clock;
    }

    @Override
    public Result<MonthlyGoal, ApplicationError> handle(CreateMonthlyGoalCommand command) {
        if (command == null || command.userId() == null) {
            return Result.failure(ApplicationError.validationError("userId", "User identifier must be provided"));
        }
        if (!isValidTargetKwh(command.targetKwh())) {
            return Result.failure(ApplicationError.validationError("targetKwh", TARGET_KWH_RANGE_MESSAGE));
        }

        YearMonth currentPeriod = YearMonth.now(clock);
        int resolvedYear = command.year() != null ? command.year() : currentPeriod.getYear();
        int resolvedMonth = command.month() != null ? command.month() : currentPeriod.getMonthValue();

        if (!isValidYear(resolvedYear)) {
            return Result.failure(ApplicationError.validationError("year", YEAR_RANGE_MESSAGE));
        }
        if (!isValidMonth(resolvedMonth)) {
            return Result.failure(ApplicationError.validationError("month", MONTH_RANGE_MESSAGE));
        }

        YearMonth targetPeriod = YearMonth.of(resolvedYear, resolvedMonth);
        if (targetPeriod.isBefore(currentPeriod)) {
            return Result.failure(ApplicationError.validationError(
                    "period",
                    pastPeriodMessage(resolvedYear, resolvedMonth, currentPeriod)
            ));
        }

        if (monthlyGoalRepository.existsByUserIdAndYearAndMonth(command.userId(), resolvedYear, resolvedMonth)) {
            return Result.failure(ApplicationError.conflict(
                    "MONTHLY_GOAL",
                    duplicatePeriodMessage(resolvedYear, resolvedMonth)
            ));
        }

        MonthlyGoal goal = MonthlyGoal.create(
                command.userId(),
                command.targetKwh(),
                resolvedYear,
                resolvedMonth,
                currentPeriod
        );
        return Result.success(monthlyGoalRepository.save(goal));
    }

    @Override
    public Result<MonthlyGoal, ApplicationError> handle(UpdateMonthlyGoalCommand command) {
        if (command == null || command.id() == null) {
            return Result.failure(ApplicationError.validationError("id", "Monthly goal identifier must be provided"));
        }
        if (command.targetKwh() != null && !isValidTargetKwh(command.targetKwh())) {
            return Result.failure(ApplicationError.validationError("targetKwh", TARGET_KWH_RANGE_MESSAGE));
        }
        if (command.year() != null && !isValidYear(command.year())) {
            return Result.failure(ApplicationError.validationError("year", YEAR_RANGE_MESSAGE));
        }
        if (command.month() != null && !isValidMonth(command.month())) {
            return Result.failure(ApplicationError.validationError("month", MONTH_RANGE_MESSAGE));
        }

        var existingOpt = monthlyGoalRepository.findById(command.id());
        if (existingOpt.isEmpty()) {
            return Result.failure(ApplicationError.notFound("MONTHLY_GOAL", String.valueOf(command.id())));
        }

        MonthlyGoal goal = existingOpt.get();
        int effectiveYear = command.year() != null ? command.year() : goal.getYear();
        int effectiveMonth = command.month() != null ? command.month() : goal.getMonth();
        YearMonth effectivePeriod = YearMonth.of(effectiveYear, effectiveMonth);
        YearMonth currentPeriod = YearMonth.now(clock);

        if (effectivePeriod.isBefore(currentPeriod)) {
            return Result.failure(ApplicationError.validationError(
                    "period",
                    pastPeriodMessage(effectiveYear, effectiveMonth, currentPeriod)
            ));
        }

        boolean periodChanged = effectiveYear != goal.getYear() || effectiveMonth != goal.getMonth();
        if (periodChanged
                && monthlyGoalRepository.existsByUserIdAndYearAndMonth(goal.getUserId(), effectiveYear, effectiveMonth)) {
            return Result.failure(ApplicationError.conflict(
                    "MONTHLY_GOAL",
                    duplicatePeriodMessage(effectiveYear, effectiveMonth)
            ));
        }

        goal.updateGoal(command.targetKwh(), command.year(), command.month(), currentPeriod);
        return Result.success(monthlyGoalRepository.save(goal));
    }

    @Override
    public Result<Void, ApplicationError> handle(DeleteMonthlyGoalCommand command) {
        if (command == null || command.id() == null) {
            return Result.failure(ApplicationError.validationError("id", "Monthly goal identifier must be provided"));
        }
        var existingOpt = monthlyGoalRepository.findById(command.id());
        if (existingOpt.isEmpty()) {
            return Result.failure(ApplicationError.notFound("MONTHLY_GOAL", String.valueOf(command.id())));
        }

        monthlyGoalRepository.deleteById(command.id());
        return Result.success(null);
    }

    private boolean isValidTargetKwh(Double targetKwh) {
        return targetKwh != null
                && Double.isFinite(targetKwh)
                && targetKwh >= MonthlyGoal.MIN_TARGET_KWH
                && targetKwh <= MonthlyGoal.MAX_TARGET_KWH;
    }

    private boolean isValidYear(int year) {
        return year >= MonthlyGoal.MIN_YEAR && year <= MonthlyGoal.MAX_YEAR;
    }

    private boolean isValidMonth(int month) {
        return month >= MonthlyGoal.MIN_MONTH && month <= MonthlyGoal.MAX_MONTH;
    }

    private String pastPeriodMessage(int year, int month, YearMonth currentPeriod) {
        return "El período %d-%02d no puede ser anterior al mes actual (%s)."
                .formatted(year, month, currentPeriod);
    }

    private String duplicatePeriodMessage(int year, int month) {
        return "Ya existe una meta de consumo mensual para el período %d-%02d."
                .formatted(year, month);
    }
}