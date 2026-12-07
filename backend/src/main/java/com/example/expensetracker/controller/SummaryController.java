package com.example.expensetracker.controller;

import com.example.expensetracker.dto.Dtos.AccountBalance;
import com.example.expensetracker.dto.Dtos.CycleSummary;
import com.example.expensetracker.dto.Dtos.MonthlySummary;
import com.example.expensetracker.dto.Dtos.YearlySummary;
import com.example.expensetracker.model.User;
import com.example.expensetracker.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;

@RestController
@RequestMapping("/api/summary")
public class SummaryController {

    private final ReportService reports;

    public SummaryController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/monthly")
    public MonthlySummary monthly(@AuthenticationPrincipal User user,
                                  @RequestParam(required = false)
                                  @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return reports.monthly(user.getId(), month != null ? month : YearMonth.now());
    }

    @GetMapping("/yearly")
    public YearlySummary yearly(@AuthenticationPrincipal User user,
                                @RequestParam(required = false) Integer year) {
        return reports.yearly(user.getId(), year != null ? year : Year.now().getValue());
    }

    @GetMapping("/cycle")
    public CycleSummary cycle(@AuthenticationPrincipal User user,
                              @RequestParam(required = false)
                              @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate start) {
        return reports.cycle(user.getId(), start);
    }

    @GetMapping("/balance")
    public AccountBalance balance(@AuthenticationPrincipal User user) {
        return reports.balance(user.getId());
    }
}
