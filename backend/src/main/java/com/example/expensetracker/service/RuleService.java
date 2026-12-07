package com.example.expensetracker.service;

import com.example.expensetracker.dto.Dtos.RuleResponse;
import com.example.expensetracker.exception.ApiException;
import com.example.expensetracker.model.Category;
import com.example.expensetracker.model.CategoryRule;
import com.example.expensetracker.model.EntryType;
import com.example.expensetracker.model.Expense;
import com.example.expensetracker.model.User;
import com.example.expensetracker.repository.CategoryRepository;
import com.example.expensetracker.repository.CategoryRuleRepository;
import com.example.expensetracker.repository.ExpenseRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class RuleService {

    private final CategoryRuleRepository rules;
    private final CategoryRepository categories;
    private final ExpenseRepository expenses;

    public RuleService(CategoryRuleRepository rules, CategoryRepository categories, ExpenseRepository expenses) {
        this.rules = rules;
        this.categories = categories;
        this.expenses = expenses;
    }

    @Transactional(readOnly = true)
    public List<RuleResponse> list(User user) {
        return rules.findByUserIdOrderByKeywordAsc(user.getId()).stream()
                .map(r -> new RuleResponse(r.getId(), r.getKeyword(), r.getCategoryName())).toList();
    }

    @Transactional
    public RuleResponse create(User user, String keyword, String categoryName) {
        String k = keyword.trim().toLowerCase();
        String c = categoryName.trim();
        if (k.isEmpty() || c.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Keyword and category are required");
        if (rules.existsByUserIdAndKeywordIgnoreCase(user.getId(), k)) {
            throw new ApiException(HttpStatus.CONFLICT, "You already have a rule for \"" + k + "\"");
        }
        CategoryRule r = rules.save(new CategoryRule(user, k, c));
        return new RuleResponse(r.getId(), r.getKeyword(), r.getCategoryName());
    }

    @Transactional
    public void delete(User user, Long id) {
        CategoryRule r = rules.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rule not found"));
        rules.delete(r);
    }

    /** Re-sorts this user's outgoing entries that are currently in "Other". Returns how many changed. */
    @Transactional
    public int applyToOther(User user) {
        List<CategoryRule> userRules = rules.findByUserIdOrderByKeywordAsc(user.getId());
        Map<String, Category> byName = new HashMap<>();
        for (Category c : categories.findByUserIdOrderByNameAsc(user.getId())) byName.put(c.getName().toLowerCase(), c);

        int changed = 0;
        for (Expense e : expenses.search(user.getId(), null, null, null)) {
            boolean incoming = e.getEntryType() == EntryType.INCOME;
            String current = e.getCategory().getName();
            if (!current.equalsIgnoreCase(incoming ? "income" : "other")) continue;
            String guess = incoming ? Categorizer.guessIncome(e.getDescription(), userRules)
                                    : Categorizer.guess(e.getDescription(), userRules);
            if (guess == null || guess.equalsIgnoreCase("other") || guess.equalsIgnoreCase("income")) continue;
            Category target = byName.get(guess.toLowerCase());
            if (target == null) {
                target = categories.save(new Category(user, guess));
                byName.put(guess.toLowerCase(), target);
            }
            e.setCategory(target);
            changed++;
        }
        return changed;
    }
}
