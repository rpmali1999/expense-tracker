package com.example.expensetracker.service;

import com.example.expensetracker.dto.Dtos.CategoryResponse;
import com.example.expensetracker.exception.ApiException;
import com.example.expensetracker.model.Category;
import com.example.expensetracker.model.User;
import com.example.expensetracker.repository.BudgetRepository;
import com.example.expensetracker.repository.CategoryRepository;
import com.example.expensetracker.repository.ExpenseRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoryService {

    private final CategoryRepository categories;
    private final ExpenseRepository expenses;
    private final BudgetRepository budgets;

    public CategoryService(CategoryRepository categories, ExpenseRepository expenses, BudgetRepository budgets) {
        this.categories = categories;
        this.expenses = expenses;
        this.budgets = budgets;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> list(User user) {
        return categories.findByUserIdOrderByNameAsc(user.getId()).stream().map(CategoryService::toDto).toList();
    }

    @Transactional
    public CategoryResponse create(User user, String name) {
        String clean = name.trim();
        if (categories.existsByUserIdAndNameIgnoreCase(user.getId(), clean)) {
            throw new ApiException(HttpStatus.CONFLICT, "Category already exists");
        }
        return toDto(categories.save(new Category(user, clean)));
    }

    @Transactional
    public CategoryResponse rename(User user, Long id, String name) {
        Category category = getOwned(user.getId(), id);
        String clean = name.trim();
        if (!category.getName().equalsIgnoreCase(clean)
                && categories.existsByUserIdAndNameIgnoreCase(user.getId(), clean)) {
            throw new ApiException(HttpStatus.CONFLICT, "Category already exists");
        }
        category.setName(clean);
        return toDto(category);
    }

    @Transactional
    public void delete(User user, Long id) {
        Category category = getOwned(user.getId(), id);
        if (expenses.existsByCategoryId(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Category has expenses; move or delete them first");
        }
        budgets.deleteByCategoryId(id);
        categories.delete(category);
    }

    /** Used by other services so every lookup checks ownership. */
    public Category getOwned(Long userId, Long id) {
        return categories.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Category not found"));
    }

    private static CategoryResponse toDto(Category c) {
        return new CategoryResponse(c.getId(), c.getName());
    }
}
