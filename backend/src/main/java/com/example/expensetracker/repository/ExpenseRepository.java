package com.example.expensetracker.repository;

import com.example.expensetracker.model.EntryType;
import com.example.expensetracker.model.Expense;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    @EntityGraph(attributePaths = "category")
    Optional<Expense> findByIdAndUserId(Long id, Long userId);

    boolean existsByCategoryId(Long categoryId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Expense e where e.user.id = :userId")
    int deleteAllByUser(@Param("userId") Long userId);

    /** Total of one kind of entry (outgoing or incoming) between two dates, inclusive. */
    @Query("""
            select coalesce(sum(e.amount), 0) from Expense e
            where e.user.id = :userId
              and e.entryType = :entryType
              and e.expenseDate >= :startDate and e.expenseDate <= :endDate
            """)
    BigDecimal sumBetween(@Param("userId") Long userId,
                          @Param("entryType") EntryType entryType,
                          @Param("startDate") LocalDate startDate,
                          @Param("endDate") LocalDate endDate);

    /** The most recent transaction that carries a balance (date first, then the order it was imported). */
    Optional<Expense> findFirstByUserIdAndBalanceIsNotNullOrderByExpenseDateDescIdDesc(Long userId);

    @EntityGraph(attributePaths = "category")
    List<Expense> findByUserIdAndExpenseDateBetween(Long userId, LocalDate start, LocalDate end);

    @Query("""
            select e from Expense e join fetch e.category
            where e.user.id = :userId
              and (:categoryId is null or e.category.id = :categoryId)
              and (:fromDate is null or e.expenseDate >= :fromDate)
              and (:toDate is null or e.expenseDate <= :toDate)
            order by e.expenseDate desc, e.id desc
            """)
    List<Expense> search(@Param("userId") Long userId,
                         @Param("categoryId") Long categoryId,
                         @Param("fromDate") LocalDate fromDate,
                         @Param("toDate") LocalDate toDate);
}
