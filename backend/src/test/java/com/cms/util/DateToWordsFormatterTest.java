package com.cms.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class DateToWordsFormatterTest {

    @Test
    void formatsClientSampleDateVerbatim() {
        assertEquals(
            "FOUR JUNE TWO THOUSAND FOUR",
            DateToWordsFormatter.formatDateInWords(LocalDate.of(2004, 6, 4))
        );
    }

    @Test
    void formatsBoundaryDaysAndYears() {
        assertEquals("ONE JANUARY TWO THOUSAND", DateToWordsFormatter.formatDateInWords(LocalDate.of(2000, 1, 1)));
        assertEquals("NINETEEN DECEMBER NINETEEN NINETY NINE", DateToWordsFormatter.formatDateInWords(LocalDate.of(1999, 12, 19)));
        assertEquals("THIRTY ONE MARCH TWO THOUSAND TWENTY SIX", DateToWordsFormatter.formatDateInWords(LocalDate.of(2026, 3, 31)));
        assertEquals("TWENTY MAY NINETEEN HUNDRED FIVE", DateToWordsFormatter.formatDateInWords(LocalDate.of(1905, 5, 20)));
        assertEquals("", DateToWordsFormatter.formatDateInWords(null));
    }

    @Test
    void formatsCourseDurationSingularAndPlural() {
        assertEquals("ONE YEAR", DateToWordsFormatter.durationYearsToWordsUpper(1));
        assertEquals("one year", DateToWordsFormatter.durationYearsToWordsLower(1));
        assertEquals("FOUR YEARS", DateToWordsFormatter.durationYearsToWordsUpper(4));
        assertEquals("four years", DateToWordsFormatter.durationYearsToWordsLower(4));
        assertEquals("", DateToWordsFormatter.durationYearsToWordsUpper(0));
    }
}
