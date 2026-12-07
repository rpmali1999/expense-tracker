package com.example.expensetracker.controller;

import com.example.expensetracker.dto.Dtos.RuleRequest;
import com.example.expensetracker.dto.Dtos.RuleResponse;
import com.example.expensetracker.model.User;
import com.example.expensetracker.service.RuleService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/rules")
public class RuleController {

    private final RuleService service;

    public RuleController(RuleService service) {
        this.service = service;
    }

    @GetMapping
    public List<RuleResponse> list(@AuthenticationPrincipal User user) {
        return service.list(user);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RuleResponse create(@AuthenticationPrincipal User user, @Valid @RequestBody RuleRequest request) {
        return service.create(user, request.keyword(), request.categoryName());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        service.delete(user, id);
    }

    @PostMapping("/apply")
    public Map<String, Integer> apply(@AuthenticationPrincipal User user) {
        return Map.of("changed", service.applyToOther(user));
    }
}
