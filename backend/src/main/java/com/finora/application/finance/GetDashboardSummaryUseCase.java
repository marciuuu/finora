package com.finora.application.finance;

import com.finora.domain.finance.CategoryExpenseTotal;
import com.finora.domain.finance.DashboardSummary;
import com.finora.domain.finance.MonthlyTotals;
import com.finora.domain.finance.TransactionRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class GetDashboardSummaryUseCase {

    static final ZoneId DEFAULT_ZONE = ZoneId.of("America/Sao_Paulo");
    private static final Pattern STRICT_YEAR_MONTH = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");

    private final TransactionRepository transactionRepository;
    private final TransactionTemplate snapshotTransaction;
    private final Clock clock;

    @Autowired
    public GetDashboardSummaryUseCase(
            TransactionRepository transactionRepository,
            PlatformTransactionManager transactionManager
    ) {
        this(transactionRepository, transactionManager, Clock.systemUTC());
    }

    GetDashboardSummaryUseCase(
            TransactionRepository transactionRepository,
            PlatformTransactionManager transactionManager,
            Clock clock
    ) {
        this.transactionRepository = Objects.requireNonNull(
                transactionRepository,
                "transactionRepository must not be null."
        );
        Objects.requireNonNull(transactionManager, "transactionManager must not be null.");
        this.snapshotTransaction = createSnapshotTransactionTemplate(transactionManager);
        this.clock = Objects.requireNonNull(clock, "clock must not be null.");
    }

    public DashboardSummary execute(UUID userId, String rawMonth) {
        Objects.requireNonNull(userId, "userId must not be null.");
        YearMonth month = resolveMonth(rawMonth);
        LocalDate firstDay = month.atDay(1);
        LocalDate lastDay = month.atEndOfMonth();

        DashboardSummary summary = snapshotTransaction.execute(status -> {
            MonthlyTotals totals = transactionRepository.summarizeMonthlyTotals(userId, firstDay, lastDay);
            List<CategoryExpenseTotal> categoryExpenses =
                    transactionRepository.summarizeMonthlyExpensesByCategory(userId, firstDay, lastDay);
            return DashboardSummary.of(month, totals, categoryExpenses);
        });
        return Objects.requireNonNull(summary, "Dashboard summary must not be null.");
    }

    private static TransactionTemplate createSnapshotTransactionTemplate(
            PlatformTransactionManager transactionManager
    ) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setReadOnly(true);
        template.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        return template;
    }

    private YearMonth resolveMonth(String rawMonth) {
        if (rawMonth == null || rawMonth.isBlank()) {
            return YearMonth.now(clock.withZone(DEFAULT_ZONE));
        }
        String trimmed = rawMonth.trim();
        if (!STRICT_YEAR_MONTH.matcher(trimmed).matches()) {
            throw invalidMonthException();
        }
        try {
            return YearMonth.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw invalidMonthException();
        }
    }

    private static TransactionValidationException invalidMonthException() {
        return new TransactionValidationException(
                List.of(new ValidationFailure("month", "Informe um mês válido no formato AAAA-MM."))
        );
    }
}
