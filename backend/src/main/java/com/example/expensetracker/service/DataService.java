package com.example.expensetracker.service;

import com.example.expensetracker.exception.ApiException;
import com.example.expensetracker.model.Category;
import com.example.expensetracker.model.User;
import com.example.expensetracker.repository.BudgetRepository;
import com.example.expensetracker.repository.CategoryRepository;
import com.example.expensetracker.repository.CategoryRuleRepository;
import com.example.expensetracker.repository.ExpenseRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/** Erases the logged-in user's own data. The login account itself is kept. */
@Service
public class DataService {

    private final ExpenseRepository expenses;
    private final BudgetRepository budgets;
    private final CategoryRuleRepository rules;
    private final CategoryRepository categories;

    public DataService(ExpenseRepository expenses, BudgetRepository budgets,
                       CategoryRuleRepository rules, CategoryRepository categories) {
        this.expenses = expenses;
        this.budgets = budgets;
        this.rules = rules;
        this.categories = categories;
    }

    @Transactional
    public Map<String, Integer> erase(User user, String scope, String confirm) {
        if (!"DELETE".equals(confirm == null ? "" : confirm.trim())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Type DELETE (in capital letters) to confirm");
        }
        Long id = user.getId();
        Map<String, Integer> removed = new LinkedHashMap<>();
        if ("transactions".equals(scope)) {
            removed.put("transactions", expenses.deleteAllByUser(id));
        } else if ("everything".equals(scope)) {
            removed.put("transactions", expenses.deleteAllByUser(id));
            removed.put("budgets", budgets.deleteAllByUser(id));
            removed.put("rules", rules.deleteAllByUser(id));
            removed.put("categories", categories.deleteAllByUser(id));
            AuthService.DEFAULT_CATEGORIES.forEach(name -> categories.save(new Category(user, name)));
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown option");
        }
        return removed;
    }
}
