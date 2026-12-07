package com.example.expensetracker.service;

import com.example.expensetracker.dto.Dtos.ImportResult;
import com.example.expensetracker.exception.ApiException;
import com.example.expensetracker.model.Category;
import com.example.expensetracker.model.EntryType;
import com.example.expensetracker.model.Expense;
import com.example.expensetracker.model.User;
import com.example.expensetracker.model.CategoryRule;
import com.example.expensetracker.repository.CategoryRepository;
import com.example.expensetracker.repository.CategoryRuleRepository;
import com.example.expensetracker.repository.ExpenseRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Imports expenses from a CSV file. Required columns: date and amount (or a bank-style "withdrawal" column).
 * Optional: category, description. Column order does not matter and common header names are accepted
 * (see ALIASES). The header row may be preceded by other lines, as in bank statements.
 */
@Service
public class ImportService {

    private static final int MAX_ROWS = 10_000;
    private static final int MAX_ERRORS = 50;
    private static final int HEADER_SEARCH_ROWS = 40;
    private static final String DEFAULT_CATEGORY = "Other";
    private static final String DEFAULT_INCOME_CATEGORY = "Income";

    // Day-first formats are used for slash/dash/dot dates (e.g. 05/12/2026 is 5 December).
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("yyyy-M-d"),
            DateTimeFormatter.ofPattern("yyyy/M/d"),
            DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ofPattern("d-M-yyyy"),
            DateTimeFormatter.ofPattern("d.M.yyyy"),
            DateTimeFormatter.ofPattern("d/M/yy"),
            DateTimeFormatter.ofPattern("d-M-yy"),
            DateTimeFormatter.ofPattern("d.M.yy"),
            monthName("d MMM yyyy"),
            monthName("d-MMM-yyyy"),
            monthName("d MMM yy"),
            monthName("d-MMM-yy"));

    /** Formats with an English month name such as "03 Sep 2026" or "3-SEP-26" (any letter case). */
    private static DateTimeFormatter monthName(String pattern) {
        return new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern)
                .toFormatter(Locale.ENGLISH);
    }

    private static final Map<String, List<String>> ALIASES = Map.of(
            "date", List.of("date", "expense date", "transaction date", "txn date"),
            "amount", List.of("amount", "debit", "cost", "value", "price",
                    "withdrawal amt.", "withdrawal amt", "withdrawal", "debit amt", "debit amount", "dr"),
            "deposit", List.of("deposit amt.", "deposit amt", "deposit", "credit", "credit amt", "credit amount", "cr"),
            "balance", List.of("closing balance", "closing bal.", "closing bal", "balance", "running balance"),
            "category", List.of("category", "type"),
            "description", List.of("description", "note", "notes", "details", "narration", "memo", "payee",
                    "particulars", "remarks", "transaction details"));

    private final ExpenseRepository expenses;
    private final CategoryRepository categories;
    private final CategoryRuleRepository ruleRepo;

    public ImportService(ExpenseRepository expenses, CategoryRepository categories,
                         CategoryRuleRepository ruleRepo) {
        this.expenses = expenses;
        this.categories = categories;
        this.ruleRepo = ruleRepo;
    }

    private record Parsed(LocalDate date, BigDecimal amount, String category, String description, EntryType type,
                          BigDecimal balance) {}

    /** Reads a CSV, Excel (.xls/.xlsx) or PDF statement. The type is detected from the file contents. */
    @Transactional
    public ImportResult importFile(User user, MultipartFile file, String pdfPassword) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please choose a file");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Could not read the file");
        }
        boolean pdf = isPdf(bytes);
        boolean excel = !pdf && looksLikeExcel(bytes);
        String text = pdf || excel ? "" : new String(bytes, StandardCharsets.UTF_8);
        if (text.startsWith("﻿")) text = text.substring(1);

        ParseOutcome outcome;
        try {
            List<List<String>> rows;
            if (pdf) {
                rows = PdfStatementParser.toRows(StatementReader.pdfLines(bytes, pdfPassword));
                if (rows.size() < 2) {
                    throw new IllegalArgumentException("No transactions found in this PDF. It may be a scanned "
                            + "picture or a layout that can't be read. Try the Excel or CSV download from your bank.");
                }
            } else if (excel) {
                rows = StatementReader.excelToRows(bytes);
            } else {
                rows = parseCsv(text, detectDelimiter(text));
            }
            outcome = parseRows(rows);
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Could not read the file. Is it a valid CSV, Excel or PDF file?");
        }
        List<Parsed> valid = outcome.valid();

        Map<String, Category> categoryByName = new HashMap<>();
        for (Category c : categories.findByUserIdOrderByNameAsc(user.getId())) {
            categoryByName.put(c.getName().toLowerCase(), c);
        }

        List<CategoryRule> userRules = ruleRepo.findByUserIdOrderByKeywordAsc(user.getId());

        // Existing expenses in the same date range, so re-importing the same file doesn't duplicate.
        Map<String, Expense> existing = new HashMap<>();
        if (!valid.isEmpty()) {
            LocalDate min = valid.stream().map(Parsed::date).min(LocalDate::compareTo).orElseThrow();
            LocalDate max = valid.stream().map(Parsed::date).max(LocalDate::compareTo).orElseThrow();
            for (Expense e : expenses.findByUserIdAndExpenseDateBetween(user.getId(), min, max)) {
                existing.putIfAbsent(key(e.getEntryType(), e.getExpenseDate(), e.getAmount(),
                        e.getCategory().getName(), e.getDescription()), e);
            }
        }

        List<Expense> toSave = new ArrayList<>();
        List<Expense> backfilled = new ArrayList<>();
        List<String> created = new ArrayList<>();
        int duplicates = 0;
        int outgoingSaved = 0;
        int incomingSaved = 0;
        for (Parsed p : valid) {
            String fallback = p.type() == EntryType.INCOME ? DEFAULT_INCOME_CATEGORY : DEFAULT_CATEGORY;
            String guessed = null;
            if (p.category().isEmpty()) {
                guessed = p.type() == EntryType.EXPENSE
                        ? Categorizer.guess(p.description(), userRules)
                        : Categorizer.guessIncome(p.description(), userRules);
            }
            String categoryName = !p.category().isEmpty() ? p.category() : guessed != null ? guessed : fallback;
            // Same row imported earlier (maybe before guessing existed, so filed under the fallback)?
            Expense same = existing.get(key(p.type(), p.date(), p.amount(), categoryName, p.description()));
            if (same != null) {
                duplicates++;
                if (same.getBalance() == null && p.balance() != null) { // fill in the balance on older rows
                    same.setBalance(p.balance());
                    backfilled.add(same);
                }
                continue;
            }
            Category category = categoryByName.get(categoryName.toLowerCase());
            if (category == null) {
                category = categories.save(new Category(user, categoryName));
                categoryByName.put(categoryName.toLowerCase(), category);
                created.add(categoryName);
            }
            Expense created1 = new Expense(user, category, p.amount(),
                    p.description().isEmpty() ? null : p.description(), p.date(), p.type());
            created1.setBalance(p.balance());
            toSave.add(created1);
            if (p.type() == EntryType.INCOME) incomingSaved++;
            else outgoingSaved++;
        }
        expenses.saveAll(toSave);
        expenses.saveAll(backfilled);

        return new ImportResult(outgoingSaved, incomingSaved, duplicates, outcome.failed(),
                outcome.errors(), created);
    }

    // ---- row parsing ----

    private record ParseOutcome(List<Parsed> valid, int failed, List<String> errors) {}

    /**
     * Finds the header row, then reads every row below it. Throws IllegalArgumentException for
     * problems with the file as a whole; problems with single rows are collected in the outcome.
     */
    static ParseOutcome parseRows(List<List<String>> rows) {
        int headerIndex = findHeaderRow(rows);
        if (headerIndex < 0) {
            String first = rows.isEmpty() ? "nothing" : String.join(", ", rows.get(0));
            throw new IllegalArgumentException("Could not find a header row with 'date' and 'amount' columns "
                    + "near the top of the file (first row: " + first + ")");
        }
        if (rows.size() - headerIndex - 1 < 1) {
            throw new IllegalArgumentException("The file has no data rows");
        }
        if (rows.size() - headerIndex - 1 > MAX_ROWS) {
            throw new IllegalArgumentException("Too many rows (maximum " + MAX_ROWS + ")");
        }

        List<String> header = rows.get(headerIndex);
        int dateCol = findColumn(header, "date");
        int amountCol = findColumn(header, "amount");
        int depositCol = findColumn(header, "deposit");
        int balanceCol = findColumn(header, "balance");
        int categoryCol = findColumn(header, "category");
        int descriptionCol = findColumn(header, "description");

        List<Parsed> valid = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        int failed = 0;

        for (int i = headerIndex + 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            if (isSeparator(row)) continue;
            if (isSummary(row)) break;

            String amountText = cell(row, amountCol);
            String depositText = cell(row, depositCol);
            if (cell(row, dateCol).isEmpty() && amountText.isEmpty() && depositText.isEmpty()) continue;
            // Bank statements: a deposit/credit row has no withdrawal amount. That is money coming in.
            boolean incoming = (amountText.isEmpty() || isZeroAmount(amountText)) && !depositText.isEmpty();
            try {
                valid.add(incoming
                        ? parseRow(row, dateCol, depositCol, categoryCol, descriptionCol, balanceCol, EntryType.INCOME)
                        : parseRow(row, dateCol, amountCol, categoryCol, descriptionCol, balanceCol, EntryType.EXPENSE));
            } catch (IllegalArgumentException e) {
                failed++;
                if (errors.size() < MAX_ERRORS) errors.add("Row " + (i + 1) + ": " + e.getMessage());
            }
        }
        return new ParseOutcome(valid, failed, errors);
    }

    private static Parsed parseRow(List<String> row, int dateCol, int amountCol, int categoryCol, int descriptionCol,
                                   int balanceCol, EntryType type) {
        LocalDate date = parseDate(cell(row, dateCol));
        BigDecimal amount = parseAmount(cell(row, amountCol));
        String category = cell(row, categoryCol);
        if (category.length() > 50) throw new IllegalArgumentException("category name is longer than 50 characters");
        String description = cell(row, descriptionCol);
        if (description.length() > 255) description = description.substring(0, 255);
        return new Parsed(date, amount, category, description, type, parseBalance(cell(row, balanceCol)));
    }

    private static LocalDate parseDate(String value) {
        if (value.isEmpty()) throw new IllegalArgumentException("date is empty");
        for (DateTimeFormatter format : DATE_FORMATS) {
            try {
                return LocalDate.parse(value, format);
            } catch (DateTimeParseException ignored) {
                // try the next format
            }
        }
        throw new IllegalArgumentException("unrecognised date '" + value + "' (use yyyy-MM-dd or dd/MM/yyyy)");
    }

    private static BigDecimal parseAmount(String value) {
        // Drops currency symbols and thousands separators: "₹1,234.50" -> 1234.50
        String cleaned = value.replaceAll("[^0-9.,-]", "").replace(",", "");
        if (cleaned.isEmpty()) throw new IllegalArgumentException("amount is empty or not a number");
        BigDecimal amount;
        try {
            amount = new BigDecimal(cleaned).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("invalid amount '" + value + "'");
        }
        if (amount.compareTo(new BigDecimal("0.01")) < 0) {
            throw new IllegalArgumentException("amount must be greater than zero");
        }
        if (amount.compareTo(new BigDecimal("9999999999")) > 0) {
            throw new IllegalArgumentException("amount is too large");
        }
        return amount;
    }

    /** A closing balance may be zero or negative; anything unreadable is simply ignored (null). */
    private static BigDecimal parseBalance(String value) {
        if (value.isEmpty()) return null;
        String cleaned = value.replaceAll("[^0-9.,-]", "").replace(",", "");
        if (cleaned.isEmpty()) return null;
        try {
            return new BigDecimal(cleaned).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean isZeroAmount(String value) {
        try {
            return new BigDecimal(value.replaceAll("[^0-9.,-]", "").replace(",", "")).signum() == 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static String cell(List<String> row, int index) {
        return index < 0 || index >= row.size() ? "" : row.get(index).trim();
    }

    private static int findColumn(List<String> header, String field) {
        List<String> names = ALIASES.get(field);
        for (int i = 0; i < header.size(); i++) {
            if (names.contains(header.get(i).trim().toLowerCase())) return i;
        }
        return -1;
    }

    /** The first row (within the top HEADER_SEARCH_ROWS) that has both a date and an amount column. */
    static int findHeaderRow(List<List<String>> rows) {
        int limit = Math.min(rows.size(), HEADER_SEARCH_ROWS);
        for (int i = 0; i < limit; i++) {
            if (findColumn(rows.get(i), "date") >= 0 && findColumn(rows.get(i), "amount") >= 0) return i;
        }
        return -1;
    }

    private static String firstCell(List<String> row) {
        for (String c : row) {
            if (!c.trim().isEmpty()) return c.trim();
        }
        return "";
    }

    /** Lines like "*********" or "-------" that banks put around the table. */
    static boolean isSeparator(List<String> row) {
        String first = firstCell(row);
        return first.length() >= 3 && first.chars().allMatch(c -> c == '*' || c == '-' || c == '=' || c == '_');
    }

    /** Bank statements end with a "STATEMENT SUMMARY" block that is not transactions. */
    static boolean isSummary(List<String> row) {
        return firstCell(row).toLowerCase().startsWith("statement summary");
    }

    static boolean isPdf(byte[] b) {
        return b.length >= 4 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F';
    }

    /** True for old .xls (OLE2) and for .xlsx/.zip files, which cannot be read as text. */
    static boolean looksLikeExcel(byte[] b) {
        if (b.length < 4) return false;
        boolean xls = (b[0] & 0xFF) == 0xD0 && (b[1] & 0xFF) == 0xCF && (b[2] & 0xFF) == 0x11 && (b[3] & 0xFF) == 0xE0;
        boolean zip = b[0] == 'P' && b[1] == 'K';
        return xls || zip;
    }

    private static String key(EntryType type, LocalDate date, BigDecimal amount, String category, String description) {
        return type + "|" + date + "|" + amount.setScale(2, RoundingMode.HALF_UP).toPlainString() + "|"
                + (description == null ? "" : description.trim().toLowerCase());
    }

    // ---- minimal CSV reader (quotes, escaped quotes, newlines inside quotes) ----

    /** Looks at the first 20 lines so a title line without separators doesn't fool the check. */
    static char detectDelimiter(String text) {
        String[] lines = text.split("\r?\n", 21);
        long commas = 0;
        long semicolons = 0;
        long tabs = 0;
        for (int i = 0; i < Math.min(lines.length, 20); i++) {
            commas += lines[i].chars().filter(c -> c == ',').count();
            semicolons += lines[i].chars().filter(c -> c == ';').count();
            tabs += lines[i].chars().filter(c -> c == '\t').count();
        }
        if (tabs > commas && tabs > semicolons) return '\t';
        return semicolons > commas ? ';' : ',';
    }

    static List<List<String>> parseCsv(String text, char delimiter) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;
        int length = text.length();

        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < length && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    cell.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == delimiter) {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < length && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString());
                cell.setLength(0);
                addIfNotBlank(rows, row);
                row = new ArrayList<>();
            } else {
                cell.append(c);
            }
        }
        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString());
            addIfNotBlank(rows, row);
        }
        return rows;
    }

    private static void addIfNotBlank(List<List<String>> rows, List<String> row) {
        if (row.stream().anyMatch(s -> !s.trim().isEmpty())) rows.add(row);
    }
}
