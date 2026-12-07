package com.example.expensetracker.service;

import com.example.expensetracker.dto.Dtos.BudgetStatus;
import com.example.expensetracker.dto.Dtos.CategoryTotal;
import com.example.expensetracker.dto.Dtos.DayTotal;
import com.example.expensetracker.dto.Dtos.MonthTotal;
import com.example.expensetracker.dto.Dtos.MonthlySummary;
import com.example.expensetracker.dto.Dtos.YearlySummary;
import com.example.expensetracker.model.EntryType;
import com.example.expensetracker.model.Expense;
import com.example.expensetracker.repository.BudgetRepository;
import com.example.expensetracker.repository.ExpenseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Month;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

@Service
public class ReportService {

    /** A budget at or above this share of its limit is flagged WARNING. */
    private static final BigDecimal WARN_PERCENT = new BigDecimal("80");

    private final ExpenseRepository expenseRepo;
    private final BudgetRepository budgetRepo;

    public ReportService(ExpenseRepository expenseRepo, BudgetRepository budgetRepo) {
        this.expenseRepo = expenseRepo;
        this.budgetRepo = budgetRepo;
    }

    @Transactional(readOnly = true)
    public MonthlySummary monthly(Long userId, YearMonth month) {
        List<Expense> list = expenseRepo.findByUserIdAndExpenseDateBetween(
                userId, month.atDay(1), month.atEndOfMonth());

        Map<Long, BigDecimal> spentByCategory = new HashMap<>();
        Map<Long, String> names = new HashMap<>();
        BigDecimal[] perDay = new BigDecimal[month.lengthOfMonth()];
        Arrays.fill(perDay, BigDecimal.ZERO);
        BigDecimal outgoing = BigDecimal.ZERO;
        BigDecimal incoming = BigDecimal.ZERO;

        for (Expense e : list) {
            if (e.getEntryType() == EntryType.INCOME) {
                incoming = incoming.add(e.getAmount());
                continue; // categories, daily chart and budgets only look at money going out
            }
            Long categoryId = e.getCategory().getId();
            spentByCategory.merge(categoryId, e.getAmount(), BigDecimal::add);
            names.putIfAbsent(categoryId, e.getCategory().getName());
            int dayIndex = e.getExpenseDate().getDayOfMonth() - 1;
            perDay[dayIndex] = perDay[dayIndex].add(e.getAmount());
            outgoing = outgoing.add(e.getAmount());
        }

        List<CategoryTotal> byCategory = spentByCategory.entrySet().stream()
                .map(en -> new CategoryTotal(en.getKey(), names.get(en.getKey()), en.getValue()))
                .sorted(Comparator.comparing(CategoryTotal::total).reversed())
                .toList();

        List<DayTotal> daily = IntStream.range(0, perDay.length)
                .mapToObj(i -> new DayTotal(month.atDay(i + 1).toString(), perDay[i]))
                .toList();

        YearMonth previous = month.minusMonths(1);
        BigDecimal previousOutgoing = expenseRepo.sumBetween(
                userId, EntryType.EXPENSE, previous.atDay(1), previous.atEndOfMonth());
        BigDecimal previousIncoming = expenseRepo.sumBetween(
                userId, EntryType.INCOME, previous.atDay(1), previous.atEndOfMonth());

        return new MonthlySummary(month.toString(), outgoing, incoming, previousOutgoing, previousIncoming,
                list.size(), byCategory, daily, statuses(userId, spentByCategory));
    }

    /** Budget progress for one month, without the rest of the summary. */
    @Transactional(readOnly = true)
    public List<BudgetStatus> budgetStatuses(Long userId, YearMonth month) {
        return monthly(userId, month).budgets();
    }

    @Transactional(readOnly = true)
    public YearlySummary yearly(Long userId, int year) {
        List<Expense> list = expenseRepo.findByUserIdAndExpenseDateBetween(
                userId, YearMonth.of(year, 1).atDay(1), YearMonth.of(year, 12).atEndOfMonth());

        BigDecimal[] outgoing = new BigDecimal[12];
        BigDecimal[] incoming = new BigDecimal[12];
        Arrays.fill(outgoing, BigDecimal.ZERO);
        Arrays.fill(incoming, BigDecimal.ZERO);
        for (Expense e : list) {
            int idx = e.getExpenseDate().getMonthValue() - 1;
            if (e.getEntryType() == EntryType.INCOME) {
                incoming[idx] = incoming[idx].add(e.getAmount());
            } else {
                outgoing[idx] = outgoing[idx].add(e.getAmount());
            }
        }

        List<MonthTotal> months = IntStream.range(0, 12)
                .mapToObj(i -> new MonthTotal(YearMonth.of(year, Month.of(i + 1)).toString(), outgoing[i], incoming[i]))
                .toList();
        BigDecimal outgoingTotal = months.stream().map(MonthTotal::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal incomingTotal = months.stream().map(MonthTotal::incoming).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new YearlySummary(year, outgoingTotal, incomingTotal, months);
    }

    private List<BudgetStatus> statuses(Long userId, Map<Long, BigDecimal> spentByCategory) {
        return budgetRepo.findByUserId(userId).stream()
                .map(b -> {
                    BigDecimal spent = spentByCategory.getOrDefault(b.getCategory().getId(), BigDecimal.ZERO);
                    BigDecimal percent = spent.multiply(BigDecimal.valueOf(100))
                            .divide(b.getMonthlyLimit(), 1, RoundingMode.HALF_UP);
                    String status = spent.compareTo(b.getMonthlyLimit()) > 0 ? "EXCEEDED"
                            : percent.compareTo(WARN_PERCENT) >= 0 ? "WARNING" : "OK";
                    return new BudgetStatus(b.getId(), b.getCategory().getId(), b.getCategory().getName(),
                            b.getMonthlyLimit(), spent, percent.doubleValue(), status);
                })
                .sorted(Comparator.comparingDouble(BudgetStatus::percentUsed).reversed())
                .toList();
    }
}
