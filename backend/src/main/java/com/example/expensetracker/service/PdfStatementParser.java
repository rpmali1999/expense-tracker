package com.example.expensetracker.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the text lines of a bank or card statement PDF into table rows
 * (Date, Description, Withdrawal Amt., Deposit Amt.) that ImportService can read like any other file.
 *
 * It is a best-effort reader for the common layout where every transaction starts with a date and
 * ends with an amount, usually followed by a running balance. When there is a balance, the direction
 * (expense or deposit) comes from whether the balance went down or up compared with the previous row.
 * When there is only one amount, it is an expense unless it is marked "Cr".
 */
final class PdfStatementParser {

    static final List<String> HEADER = List.of("Date", "Description", "Withdrawal Amt.", "Deposit Amt.", "Closing Balance");

    private static final Pattern START = Pattern.compile(
            "^(\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{2,4}|\\d{4}-\\d{2}-\\d{2}|\\d{1,2}[ -][A-Za-z]{3}[ -]\\d{2,4})\\s+(.+)$");
    private static final Pattern AMOUNT = Pattern.compile(
            "(?<![\\d.,])(\\d[\\d,]*\\.\\d{2})(?![\\d.])(\\s*(?:Cr|CR|cr|Dr|DR|dr)\\b)?");
    private static final Pattern TRAILING_DATE = Pattern.compile("\\s+\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{2,4}$");
    private static final Pattern CREDIT_WORDS = Pattern.compile(
            "(?i)\\b(NEFT CR|IMPS CR|SALARY|INTEREST|REFUND|REVERSAL|CASHBACK|DEPOSIT|CREDIT|RECEIVED|CR)\\b");

    private PdfStatementParser() {}

    static List<List<String>> toRows(List<String> lines) {
        List<List<String>> rows = new ArrayList<>();
        rows.add(new ArrayList<>(HEADER));

        BigDecimal previousBalance = null;
        List<String> current = null;
        int continuationLines = 0;

        for (String raw : lines) {
            String line = raw.trim().replaceAll("\\s+", " ");
            if (line.isEmpty()) continue;
            String lower = line.toLowerCase();
            if (lower.startsWith("statement summary")) break;

            Matcher start = START.matcher(line);
            if (start.matches()) {
                String date = start.group(1);
                String rest = start.group(2);

                List<BigDecimal> numbers = new ArrayList<>();
                List<Boolean> markedCredit = new ArrayList<>();
                int firstAmountAt = -1;
                Matcher amounts = AMOUNT.matcher(rest);
                while (amounts.find()) {
                    if (firstAmountAt < 0) firstAmountAt = amounts.start();
                    numbers.add(new BigDecimal(amounts.group(1).replace(",", "")));
                    String suffix = amounts.group(2);
                    markedCredit.add(suffix != null && suffix.trim().equalsIgnoreCase("cr"));
                }
                if (numbers.isEmpty()) {
                    current = null; // a date line with no amount is not a transaction
                    continue;
                }

                String description = rest.substring(0, firstAmountAt).trim();
                Matcher trailing = TRAILING_DATE.matcher(description);
                while (trailing.find()) { // drop the value date that banks print after the reference number
                    description = description.substring(0, trailing.start()).trim();
                    trailing = TRAILING_DATE.matcher(description);
                }

                BigDecimal amount;
                String balanceText = "";
                boolean credit;
                if (numbers.size() >= 2) {
                    amount = numbers.get(numbers.size() - 2);
                    BigDecimal balance = numbers.get(numbers.size() - 1);
                    credit = previousBalance != null
                            ? balance.compareTo(previousBalance) > 0
                            : CREDIT_WORDS.matcher(description).find();
                    previousBalance = balance;
                    balanceText = balance.toPlainString();
                } else {
                    amount = numbers.get(0);
                    credit = markedCredit.get(0);
                }

                String amountText = amount.toPlainString();
                current = new ArrayList<>(List.of(date, description,
                        credit ? "" : amountText, credit ? amountText : "", balanceText));
                rows.add(current);
                continuationLines = 0;
            } else if (current != null && continuationLines < 2 && !isBoilerplate(lower)
                    && !AMOUNT.matcher(line).find()) {
                // Narration that wrapped onto the next line.
                current.set(1, current.get(1) + " " + line);
                continuationLines++;
            }
        }
        return rows;
    }

    private static boolean isBoilerplate(String lower) {
        return lower.contains("page") || lower.contains("narration") || lower.contains("withdrawal")
                || lower.contains("balance") || lower.contains("statement") || lower.contains("account");
    }
}
