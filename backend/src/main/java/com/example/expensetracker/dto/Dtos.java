package com.example.expensetracker.dto;

import com.example.expensetracker.model.EntryType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class Dtos {

    private Dtos() {}

    // ---- auth ----
    public record AuthRequest(
            @NotBlank @Size(min = 3, max = 50) String username,
            @NotBlank @Size(min = 8, max = 100) String password) {}

    public record AuthResponse(String token, String username) {}

    // ---- categories ----
    public record CategoryRequest(@NotBlank @Size(max = 50) String name) {}

    public record CategoryResponse(Long id, String name) {}

    // ---- expenses ----
    /** type is EXPENSE (money out) or INCOME (money in); leave it out for EXPENSE. */
    public record ExpenseRequest(
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @Size(max = 255) String description,
            @NotNull LocalDate date,
            @NotNull Long categoryId,
            EntryType type) {}

    public record ExpenseResponse(Long id, BigDecimal amount, String description,
                                  LocalDate date, Long categoryId, String categoryName, EntryType type) {}

    // ---- import ----
    /** imported counts outgoing rows saved; incomeImported counts incoming (deposit/credit) rows saved. */
    public record ImportResult(int imported, int incomeImported, int duplicatesSkipped, int failed,
                               List<String> errors, List<String> categoriesCreated) {}

    // ---- budgets ----
    public record BudgetRequest(
            @NotNull Long categoryId,
            @NotNull @DecimalMin("0.01") BigDecimal monthlyLimit) {}

    public record BudgetResponse(Long id, Long categoryId, String categoryName, BigDecimal monthlyLimit) {}

    /** status is OK, WARNING (80% or more used) or EXCEEDED. */
    public record BudgetStatus(Long budgetId, Long categoryId, String categoryName,
                               BigDecimal monthlyLimit, BigDecimal spent,
                               double percentUsed, String status) {}

    // ---- reports ----
    public record CategoryTotal(Long categoryId, String categoryName, BigDecimal total) {}

    public record DayTotal(String date, BigDecimal total) {}

    /**
     * total is the outgoing money for the month and incoming is the money received. The previous* values are for
     * the month before. count includes both kinds. byCategory, daily and budgets only look at outgoing money.
     */
    public record MonthlySummary(String month, BigDecimal total, BigDecimal incoming,
                                 BigDecimal previousTotal, BigDecimal previousIncoming, int count,
                                 List<CategoryTotal> byCategory, List<DayTotal> daily,
                                 List<BudgetStatus> budgets) {}

    public record MonthTotal(String month, BigDecimal total, BigDecimal incoming) {}

    public record YearlySummary(int year, BigDecimal total, BigDecimal incomingTotal, List<MonthTotal> months) {}

    public record RuleRequest(@NotBlank @Size(max = 100) String keyword, @NotBlank @Size(max = 50) String categoryName) {}

    public record RuleResponse(Long id, String keyword, String categoryName) {}

    /** One pay cycle: from a salary credit up to the day before the next one. */
    public record CycleSummary(List<String> cycleStarts, String start, String end, boolean open,
                               BigDecimal salary, BigDecimal otherIncoming, BigDecimal spent, BigDecimal remaining,
                               int days, int count, List<CategoryTotal> byCategory, List<DayTotal> daily) {}

    /** Latest account balance known from an imported statement; balance is null if there is none. */
    public record AccountBalance(BigDecimal balance, String asOf, String statementDate,
                                 BigDecimal statementBalance, boolean estimated) {}

    /** scope: "transactions" or "everything". confirm must be the word DELETE. */
    public record EraseRequest(@NotBlank String scope, @NotBlank String confirm) {}
}
