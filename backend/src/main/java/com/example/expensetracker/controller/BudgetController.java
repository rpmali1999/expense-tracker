package com.example.expensetracker.controller;

import com.example.expensetracker.dto.Dtos.BudgetRequest;
import com.example.expensetracker.dto.Dtos.BudgetResponse;
import com.example.expensetracker.dto.Dtos.BudgetStatus;
import com.example.expensetracker.model.User;
import com.example.expensetracker.service.BudgetService;
import com.example.expensetracker.service.ReportService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/budgets")
public class BudgetController {

    private final BudgetService budgets;
    private final ReportService reports;

    public BudgetController(BudgetService budgets, ReportService reports) {
        this.budgets = budgets;
        this.reports = reports;
    }

    @GetMapping
    public List<BudgetResponse> list(@AuthenticationPrincipal User user) {
        return budgets.list(user);
    }

    /** Creates a budget, or updates the limit if the category already has one. */
    @PostMapping
    public BudgetResponse upsert(@AuthenticationPrincipal User user, @Valid @RequestBody BudgetRequest request) {
        return budgets.upsert(user, request);
    }

    /** Spent vs limit for each budget in a month (defaults to the current month), formatted yyyy-MM. */
    @GetMapping("/status")
    public List<BudgetStatus> status(@AuthenticationPrincipal User user,
                                     @RequestParam(required = false)
                                     @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return reports.budgetStatuses(user.getId(), month != null ? month : YearMonth.now());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        budgets.delete(user, id);
    }
}
