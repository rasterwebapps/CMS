package com.cms.util;

import java.time.LocalDate;
import java.time.Month;

/**
 * Deterministic formatter converting dates and numeric course durations into English words
 * matching the SKS College of Nursing Transfer Certificate & Course Completion Certificate formats.
 *
 * <p>Examples:
 * <ul>
 *   <li>{@code 2004-06-04} → {@code "FOUR JUNE TWO THOUSAND FOUR"}</li>
 *   <li>{@code 2000-01-31} → {@code "THIRTY ONE JANUARY TWO THOUSAND"}</li>
 *   <li>{@code 1999-12-19} → {@code "NINETEEN DECEMBER ONE THOUSAND NINE HUNDRED NINETY NINE"}</li>
 *   <li>{@code durationToWords(4)} → {@code "FOUR"}</li>
 * </ul>
 */
public final class DateToWordsFormatter {

    private static final String[] ONES = {
        "", "ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT", "NINE",
        "TEN", "ELEVEN", "TWELVE", "THIRTEEN", "FOURTEEN", "FIFTEEN", "SIXTEEN",
        "SEVENTEEN", "EIGHTEEN", "NINETEEN"
    };

    private static final String[] TENS = {
        "", "", "TWENTY", "THIRTY", "FORTY", "FIFTY", "SIXTY", "SEVENTY", "EIGHTY", "NINETY"
    };

    private DateToWordsFormatter() {
    }

    public static String formatDateInWords(LocalDate date) {
        if (date == null) {
            return "";
        }
        String dayWords = numberToWords(date.getDayOfMonth());
        String monthWord = monthName(date.getMonth());
        String yearWords = yearToWords(date.getYear());
        return (dayWords + " " + monthWord + " " + yearWords).trim();
    }

    public static String durationYearsToWordsUpper(int years) {
        if (years <= 0) {
            return "";
        }
        String unit = years == 1 ? "YEAR" : "YEARS";
        return numberToWords(years) + " " + unit;
    }

    public static String durationYearsToWordsLower(int years) {
        return durationYearsToWordsUpper(years).toLowerCase();
    }

    public static String numberToWords(int n) {
        if (n < 0) {
            throw new IllegalArgumentException("Number must be non-negative: " + n);
        }
        if (n == 0) {
            return "ZERO";
        }
        if (n < 20) {
            return ONES[n];
        }
        if (n < 100) {
            int ten = n / 10;
            int rem = n % 10;
            return rem == 0 ? TENS[ten] : TENS[ten] + " " + ONES[rem];
        }
        if (n < 1000) {
            int hundred = n / 100;
            int rem = n % 100;
            return rem == 0
                ? ONES[hundred] + " HUNDRED"
                : ONES[hundred] + " HUNDRED " + numberToWords(rem);
        }
        int thousand = n / 1000;
        int rem = n % 1000;
        return rem == 0
            ? numberToWords(thousand) + " THOUSAND"
            : numberToWords(thousand) + " THOUSAND " + numberToWords(rem);
    }

    private static String yearToWords(int year) {
        if (year >= 2000) {
            return numberToWords(year);
        }
        // 1900–1999: e.g., 1998 -> "NINETEEN NINETY EIGHT", 1990 -> "NINETEEN NINETY", 1900 -> "NINETEEN HUNDRED"
        if (year >= 1900) {
            int rem = year - 1900;
            if (rem == 0) {
                return "NINETEEN HUNDRED";
            }
            if (rem < 10) {
                return "NINETEEN HUNDRED " + ONES[rem];
            }
            return "NINETEEN " + numberToWords(rem);
        }
        return numberToWords(year);
    }

    private static String monthName(Month month) {
        return month.name();
    }
}
