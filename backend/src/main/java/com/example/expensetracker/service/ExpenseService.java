package com.example.expensetracker.service;

import com.example.expensetracker.dto.Dtos.ExpenseRequest;
import com.example.expensetracker.dto.Dtos.ExpenseResponse;
import com.example.expensetracker.exception.ApiException;
import com.example.expensetracker.model.Category;
import com.example.expensetracker.model.EntryType;
import com.example.expensetracker.model.Expense;
import com.example.expensetracker.model.User;
import com.example.expensetracker.repository.ExpenseRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class ExpenseService {

    private final ExpenseRepository expenses;
    private final CategoryService categoryService;

    public ExpenseService(ExpenseRepository expenses, CategoryService categoryService) {
        this.expenses = expenses;
        this.categoryService = categoryService;
    }

    /** type is optional: null returns both outgoing and incoming entries. */
    @Transactional(readOnly = true)
    public List<ExpenseResponse> list(User user, Long categoryId, LocalDate from, LocalDate to, EntryType type) {
        return expenses.search(user.getId(), categoryId, from, to).stream()
                .filter(e -> type == null || e.getEntryType() == type)
                .map(ExpenseService::toDto)
                .toList();
    }

    @Transactional
    public ExpenseResponse create(User user, ExpenseRequest req) {
        Category category = categoryService.getOwned(user.getId(), req.categoryId());
        Expense expense = new Expense(user, category, req.amount(), clean(req.description()),
                req.date(), req.type());
        return toDto(expenses.save(expense));
    }

    @Transactional
    public ExpenseResponse update(User user, Long id, ExpenseRequest req) {
        Expense expense = getOwned(user.getId(), id);
        expense.setCategory(categoryService.getOwned(user.getId(), req.categoryId()));
        expense.setAmount(req.amount());
        expense.setDescription(clean(req.description()));
        expense.setExpenseDate(req.date());
        expense.setEntryType(req.type());
        return toDto(expense);
    }

    @Transactional
    public void delete(User user, Long id) {
        expenses.delete(getOwned(user.getId(), id));
    }

    private Expense getOwned(Long userId, Long id) {
        return expenses.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Expense not found"));
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }

    private static ExpenseResponse toDto(Expense e) {
        return new ExpenseResponse(e.getId(), e.getAmount(), e.getDescription(), e.getExpenseDate(),
                e.getCategory().getId(), e.getCategory().getName(), e.getEntryType());
    }
}
