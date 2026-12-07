package com.example.expensetracker.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One transaction: money going out (EXPENSE) or coming in (INCOME). */
@Entity
@Table(name = "expenses")
public class Expense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(length = 255)
    private String description;

    @Column(name = "expense_date", nullable = false)
    private LocalDate expenseDate;

    // The default lets the column be added to an existing database: old rows become EXPENSE.
    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false, length = 10,
            columnDefinition = "varchar(10) default 'EXPENSE' not null")
    private EntryType entryType = EntryType.EXPENSE;

    /** Account balance after this transaction, when the imported statement has a closing-balance column. */
    @Column(precision = 14, scale = 2)
    private BigDecimal balance;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id")
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    protected Expense() {}

    public Expense(User user, Category category, BigDecimal amount, String description,
                   LocalDate expenseDate, EntryType entryType) {
        this.user = user;
        this.category = category;
        this.amount = amount;
        this.description = description;
        this.expenseDate = expenseDate;
        this.entryType = entryType == null ? EntryType.EXPENSE : entryType;
    }

    public Long getId() { return id; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public LocalDate getExpenseDate() { return expenseDate; }
    public void setExpenseDate(LocalDate expenseDate) { this.expenseDate = expenseDate; }
    public EntryType getEntryType() { return entryType == null ? EntryType.EXPENSE : entryType; }
    public void setEntryType(EntryType entryType) { this.entryType = entryType == null ? EntryType.EXPENSE : entryType; }
    public BigDecimal getBalance() { return balance; }
    public void setBalance(BigDecimal balance) { this.balance = balance; }
    public Category getCategory() { return category; }
    public void setCategory(Category category) { this.category = category; }
    public User getUser() { return user; }
}
