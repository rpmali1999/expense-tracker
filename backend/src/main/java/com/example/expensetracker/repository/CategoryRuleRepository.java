package com.example.expensetracker.repository;

import com.example.expensetracker.model.CategoryRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CategoryRuleRepository extends JpaRepository<CategoryRule, Long> {
    List<CategoryRule> findByUserIdOrderByKeywordAsc(Long userId);

    Optional<CategoryRule> findByIdAndUserId(Long id, Long userId);

    boolean existsByUserIdAndKeywordIgnoreCase(Long userId, String keyword);
}
