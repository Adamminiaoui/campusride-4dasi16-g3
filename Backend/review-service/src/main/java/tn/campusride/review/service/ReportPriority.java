package tn.campusride.review.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

public enum ReportPriority {
    LOW, MEDIUM, HIGH;

    private static final Pattern SEVERE = Pattern.compile(
            "\\b(menaces?|harcelements?|violences?|racisme|racistes?|discriminations?|agressions?)\\b");
    private static final Pattern MODERATE = Pattern.compile(
            "\\b(insultes?|injures?|spam|fraudes?|arnaques?|propos offensants?)\\b");

    public static ReportPriority calculate(String reason, long confirmedCount) {
        String text = Normalizer.normalize(reason.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        if (confirmedCount >= 2 || SEVERE.matcher(text).find()) return HIGH;
        boolean moderate = MODERATE.matcher(text).find();
        if (moderate && confirmedCount > 0) return HIGH;
        return moderate || confirmedCount > 0 ? MEDIUM : LOW;
    }
}
