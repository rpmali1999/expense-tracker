package com.example.expensetracker.model;

import jakarta.persistence.*;

/** "If the description contains this keyword, use this category." */
@Entity
@Table(name = "category_rules")
public class CategoryRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String keyword;

    @Column(name = "category_name", nullable = false, length = 50)
    private String categoryName;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    protected CategoryRule() {}

    public CategoryRule(User user, String keyword, String categoryName) {
        this.user = user;
        this.keyword = keyword;
        this.categoryName = categoryName;
    }

    public Long getId() { return id; }
    public String getKeyword() { return keyword; }
    public String getCategoryName() { return categoryName; }
    public User getUser() { return user; }
}
