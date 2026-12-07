package com.example.expensetracker.repository;

import com.example.expensetracker.model.CategoryRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CategoryRuleRepository extends JpaRepository<CategoryRule, Long> {
    List<CategoryRule> findByUserIdOrderByKeywordAsc(Long userId);

    Optional<CategoryRule> findByIdAndUserId(Long id, Long userId);

    boolean existsByUserIdAndKeywordIgnoreCase(Long userId, String keyword);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from CategoryRule r where r.user.id = :userId")
    int deleteAllByUser(@Param("userId") Long userId);
}
