package com.example.expensetracker.service;

import com.example.expensetracker.dto.Dtos.BudgetRequest;
import com.example.expensetracker.dto.Dtos.BudgetResponse;
import com.example.expensetracker.exception.ApiException;
import com.example.expensetracker.model.Budget;
import com.example.expensetracker.model.Category;
import com.example.expensetracker.model.User;
import com.example.expensetracker.repository.BudgetRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class BudgetService {

    private final BudgetRepository budgets;
    private final CategoryService categoryService;

    public BudgetService(BudgetRepository budgets, CategoryService categoryService) {
        this.budgets = budgets;
        this.categoryService = categoryService;
    }

    @Transactional(readOnly = true)
    public List<BudgetResponse> list(User user) {
        return budgets.findByUserId(user.getId()).stream().map(BudgetService::toDto).toList();
    }

    /** One budget per category: creates it, or updates the limit if it already exists. */
    @Transactional
    public BudgetResponse upsert(User user, BudgetRequest req) {
        Category category = categoryService.getOwned(user.getId(), req.categoryId());
        Budget budget = budgets.findByUserIdAndCategoryId(user.getId(), category.getId())
                .orElseGet(() -> new Budget(user, category, req.monthlyLimit()));
        budget.setMonthlyLimit(req.monthlyLimit());
        return toDto(budgets.save(budget));
    }

    @Transactional
    public void delete(User user, Long id) {
        Budget budget = budgets.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Budget not found"));
        budgets.delete(budget);
    }

    private static BudgetResponse toDto(Budget b) {
        return new BudgetResponse(b.getId(), b.getCategory().getId(), b.getCategory().getName(), b.getMonthlyLimit());
    }
}
