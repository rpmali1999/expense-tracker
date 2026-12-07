package com.example.expensetracker.service;

import com.example.expensetracker.dto.Dtos.AuthRequest;
import com.example.expensetracker.dto.Dtos.AuthResponse;
import com.example.expensetracker.exception.ApiException;
import com.example.expensetracker.model.Category;
import com.example.expensetracker.model.User;
import com.example.expensetracker.repository.CategoryRepository;
import com.example.expensetracker.repository.UserRepository;
import com.example.expensetracker.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AuthService {

    static final List<String> DEFAULT_CATEGORIES = List.of(
            "Food", "Transport", "Housing", "Utilities", "Entertainment", "Health", "Shopping", "Other", "Income", "Salary");

    private final UserRepository users;
    private final CategoryRepository categories;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthService(UserRepository users, CategoryRepository categories,
                       PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.categories = categories;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    @Transactional
    public AuthResponse register(AuthRequest req) {
        String username = normalize(req.username());
        if (users.existsByUsername(username)) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already taken");
        }
        User user = users.save(new User(username, encoder.encode(req.password())));
        DEFAULT_CATEGORIES.forEach(name -> categories.save(new Category(user, name)));
        return new AuthResponse(jwt.generate(user.getUsername()), user.getUsername());
    }

    @Transactional(readOnly = true)
    public AuthResponse login(AuthRequest req) {
        User user = users.findByUsername(normalize(req.username()))
                .filter(u -> encoder.matches(req.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid username or password"));
        return new AuthResponse(jwt.generate(user.getUsername()), user.getUsername());
    }

    private static String normalize(String username) {
        return username.trim().toLowerCase();
    }
}
