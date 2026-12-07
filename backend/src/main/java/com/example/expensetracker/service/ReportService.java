package com.example.expensetracker.service;

import com.example.expensetracker.dto.Dtos.AccountBalance;
import com.example.expensetracker.dto.Dtos.BudgetStatus;
import com.example.expensetracker.dto.Dtos.CategoryTotal;
import com.example.expensetracker.dto.Dtos.CycleSummary;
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
import java.time.LocalDate;
import java.time.Month;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.TreeSet;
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


    /**
     * Pay-cycle report. A cycle starts on a day with incoming money in the "Salary" category and ends the day
     * before the next salary. Salary credits less than 10 days after the previous cycle start are treated as part
     * of that same cycle. If cycleStart is null the latest cycle is used.
     */
    @Transactional(readOnly = true)
    public CycleSummary cycle(Long userId, LocalDate cycleStart) {
        LocalDate today = LocalDate.now();
        List<Expense> all = expenseRepo.findByUserIdAndExpenseDateBetween(
                userId, LocalDate.of(2000, 1, 1), today.plusYears(1));

        // Salary = incoming entries in the "Salary" category. If there are none, use the biggest incoming
        // entry of each calendar month, so the report works without any setup.
        java.util.Set<Long> salaryIds = new java.util.HashSet<>();
        for (Expense e : all) {
            if (e.getEntryType() == EntryType.INCOME && "salary".equalsIgnoreCase(e.getCategory().getName())) {
                salaryIds.add(e.getId());
            }
        }
        if (salaryIds.isEmpty()) {
            Map<YearMonth, Expense> biggest = new HashMap<>();
            for (Expense e : all) {
                if (e.getEntryType() != EntryType.INCOME) continue;
                biggest.merge(YearMonth.from(e.getExpenseDate()), e,
                        (a, b) -> b.getAmount().compareTo(a.getAmount()) > 0 ? b : a);
            }
            biggest.values().forEach(e -> salaryIds.add(e.getId()));
        }
        TreeSet<LocalDate> salaryDates = new TreeSet<>();
        for (Expense e : all) {
            if (salaryIds.contains(e.getId())) salaryDates.add(e.getExpenseDate());
        }
        List<LocalDate> starts = new ArrayList<>();
        for (LocalDate d : salaryDates) {
            if (starts.isEmpty() || ChronoUnit.DAYS.between(starts.get(starts.size() - 1), d) >= 10) starts.add(d);
        }
        List<String> startLabels = starts.stream().map(LocalDate::toString).toList();
        if (starts.isEmpty()) {
            return new CycleSummary(startLabels, null, null, false, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, List.of(), List.of());
        }

        int idx = starts.size() - 1;
        if (cycleStart != null) {
            for (int i = 0; i < starts.size(); i++) if (!starts.get(i).isAfter(cycleStart)) idx = i;
            if (cycleStart.isBefore(starts.get(0))) idx = 0;
        }
        LocalDate start = starts.get(idx);
        boolean open = idx == starts.size() - 1;
        LocalDate end = open ? today : starts.get(idx + 1).minusDays(1);
        if (end.isBefore(start)) end = start;

        BigDecimal salary = BigDecimal.ZERO;
        BigDecimal otherIncoming = BigDecimal.ZERO;
        BigDecimal spent = BigDecimal.ZERO;
        int count = 0;
        Map<Long, BigDecimal> byCat = new HashMap<>();
        Map<Long, String> names = new HashMap<>();
        int length = (int) ChronoUnit.DAYS.between(start, end) + 1;
        BigDecimal[] perDay = new BigDecimal[length];
        Arrays.fill(perDay, BigDecimal.ZERO);

        for (Expense e : all) {
            LocalDate d = e.getExpenseDate();
            if (d.isBefore(start) || d.isAfter(end)) continue;
            count++;
            if (e.getEntryType() == EntryType.INCOME) {
                if (salaryIds.contains(e.getId())) salary = salary.add(e.getAmount());
                else otherIncoming = otherIncoming.add(e.getAmount());
                continue;
            }
            spent = spent.add(e.getAmount());
            Long cid = e.getCategory().getId();
            byCat.merge(cid, e.getAmount(), BigDecimal::add);
            names.putIfAbsent(cid, e.getCategory().getName());
            int i = (int) ChronoUnit.DAYS.between(start, d);
            perDay[i] = perDay[i].add(e.getAmount());
        }

        List<CategoryTotal> byCategory = byCat.entrySet().stream()
                .map(en -> new CategoryTotal(en.getKey(), names.get(en.getKey()), en.getValue()))
                .sorted(Comparator.comparing(CategoryTotal::total).reversed())
                .toList();
        List<DayTotal> daily = IntStream.range(0, length)
                .mapToObj(i -> new DayTotal(start.plusDays(i).toString(), perDay[i]))
                .toList();

        BigDecimal remaining = salary.add(otherIncoming).subtract(spent);
        return new CycleSummary(startLabels, start.toString(), end.toString(), open, salary, otherIncoming,
                spent, remaining, length, count, byCategory, daily);
    }

    /**
     * Latest balance from an imported statement, plus everything entered after that statement row
     * (incoming adds, outgoing subtracts), so the figure is as of the newest entry.
     */
    @Transactional(readOnly = true)
    public AccountBalance balance(Long userId) {
        Expense last = expenseRepo.findFirstByUserIdAndBalanceIsNotNullOrderByExpenseDateDescIdDesc(userId)
                .orElse(null);
        if (last == null) return new AccountBalance(null, null, null, null, false);

        BigDecimal balance = last.getBalance();
        LocalDate asOf = last.getExpenseDate();
        boolean estimated = false;
        for (Expense e : expenseRepo.findByUserIdAndExpenseDateBetween(
                userId, last.getExpenseDate(), LocalDate.now().plusYears(1))) {
            boolean after = e.getExpenseDate().isAfter(last.getExpenseDate())
                    || (e.getExpenseDate().isEqual(last.getExpenseDate()) && e.getId() > last.getId());
            if (!after || e.getBalance() != null) continue;
            balance = e.getEntryType() == EntryType.INCOME
                    ? balance.add(e.getAmount()) : balance.subtract(e.getAmount());
            if (e.getExpenseDate().isAfter(asOf)) asOf = e.getExpenseDate();
            estimated = true;
        }
        return new AccountBalance(balance, asOf.toString(), last.getExpenseDate().toString(),
                last.getBalance(), estimated);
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
