package com.example.expensetracker.service;

import com.example.expensetracker.model.CategoryRule;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Guesses a category from a description. The user's own rules win; then built-in keywords.
 * Returns null when nothing matches.
 */
public final class Categorizer {

    private static final Map<String, List<String>> BUILT_IN = new LinkedHashMap<>();

    static {
        BUILT_IN.put("Food", List.of("swiggy", "zomato", "restaurant", "cafe", "dominos", "domino's", "pizza",
                "mcdonald", "kfc", "burger", "bakery", "sweets", "hotel", "dining", "bigbasket", "blinkit",
                "zepto", "grocery", "supermarket", "dmart", "milk", "kirana"));
        BUILT_IN.put("Transport", List.of("petrol", "diesel", "fuel", "uber", "ola ", "olacabs", "rapido", "fastag",
                "irctc", "railway", "metro", "redbus", "toll", "parking", "vehicle", "cycle", "garage", "motors", "tyre", "indian oil", "hpcl", "bpcl", "bharat petroleum"));
        BUILT_IN.put("Utilities", List.of("electricity", "bescom", "msedcl", "tata power", "adani electricity",
                "recharge", "jio", "airtel", "vodafone", "vi prepaid", "broadband", "water bill", "gas bill",
                "mahanagar gas", "dth", "tata play", "postpaid"));
        BUILT_IN.put("Entertainment", List.of("netflix", "spotify", "hotstar", "prime video", "youtube", "bookmyshow",
                "pvr", "inox", "gaming", "sonyliv", "zee5"));
        BUILT_IN.put("Health", List.of("hospital", "pharmacy", "medical", "medplus", "apollo", "1mg", "pharmeasy",
                "clinic", "diagnostic", "doctor", "dental"));
        BUILT_IN.put("Shopping", List.of("amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "reliance retail",
                "lifestyle", "mall", "bazaar", "bazar", "westside", "croma", "decathlon", "ikea"));
        BUILT_IN.put("Investments", List.of("mf utilities", "mutual fund", "sip ", "groww", "zerodha", "kuvera",
                "coin by zerodha", "nps ", "ppf", "lic of india", "insurance"));
        BUILT_IN.put("Loans", List.of("emi ", "loan", "chq s", "bajaj fin", "home credit"));
        BUILT_IN.put("Credit Card", List.of("autopay si", "billpay", "credit card", "cc payment"));
        BUILT_IN.put("Housing", List.of("house rent", "flat rent", "maintenance", "housing society", "property tax"));
    }

    private static final Map<String, List<String>> INCOME = new LinkedHashMap<>();

    static {
        INCOME.put("Salary", List.of("salary", "payroll", "sal credit"));
        INCOME.put("Interest", List.of("int.pd", "interest", "int pd"));
    }

    private Categorizer() {}

    /** Same idea as guess(), for incoming money. Returns null when nothing matches. */
    public static String guessIncome(String description, List<CategoryRule> userRules) {
        if (description == null || description.isBlank()) return null;
        String text = description.toLowerCase(Locale.ROOT);
        List<CategoryRule> rules = new ArrayList<>(userRules);
        rules.sort((a, b) -> b.getKeyword().length() - a.getKeyword().length());
        for (CategoryRule r : rules) {
            if (text.contains(r.getKeyword().toLowerCase(Locale.ROOT))) return r.getCategoryName();
        }
        for (Map.Entry<String, List<String>> e : INCOME.entrySet()) {
            for (String k : e.getValue()) {
                if (containsWord(text, k)) return e.getKey();
            }
        }
        return null;
    }

    /** True if text contains k and the character before it is not a letter/digit (so "emi" won't match "premium"). */
    private static boolean containsWord(String text, String k) {
        int from = 0;
        while (true) {
            int i = text.indexOf(k, from);
            if (i < 0) return false;
            if (i == 0 || !Character.isLetterOrDigit(text.charAt(i - 1))) return true;
            from = i + 1;
        }
    }

    public static String guess(String description, List<CategoryRule> userRules) {
        if (description == null || description.isBlank()) return null;
        String text = description.toLowerCase(Locale.ROOT);

        List<CategoryRule> rules = new ArrayList<>(userRules);
        rules.sort((a, b) -> b.getKeyword().length() - a.getKeyword().length()); // most specific first
        for (CategoryRule r : rules) {
            if (text.contains(r.getKeyword().toLowerCase(Locale.ROOT))) return r.getCategoryName();
        }
        for (Map.Entry<String, List<String>> e : BUILT_IN.entrySet()) {
            for (String k : e.getValue()) {
                if (containsWord(text, k)) return e.getKey();
            }
        }
        return null;
    }
}
