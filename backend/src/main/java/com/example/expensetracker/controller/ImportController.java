package com.example.expensetracker.controller;

import com.example.expensetracker.dto.Dtos.ImportResult;
import com.example.expensetracker.model.User;
import com.example.expensetracker.service.ImportService;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/import")
public class ImportController {

    private final ImportService importService;

    public ImportController(ImportService importService) {
        this.importService = importService;
    }

    @PostMapping(path = "/expenses", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportResult importExpenses(@AuthenticationPrincipal User user,
                                       @RequestParam("file") MultipartFile file,
                                       @RequestParam(value = "password", required = false) String password) {
        return importService.importFile(user, file, password);
    }
}
