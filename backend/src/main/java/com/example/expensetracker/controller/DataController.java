package com.example.expensetracker.controller;

import com.example.expensetracker.dto.Dtos.EraseRequest;
import com.example.expensetracker.model.User;
import com.example.expensetracker.service.DataService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/data")
public class DataController {

    private final DataService service;

    public DataController(DataService service) {
        this.service = service;
    }

    @PostMapping("/erase")
    public Map<String, Integer> erase(@AuthenticationPrincipal User user, @Valid @RequestBody EraseRequest request) {
        return service.erase(user, request.scope(), request.confirm());
    }
}
