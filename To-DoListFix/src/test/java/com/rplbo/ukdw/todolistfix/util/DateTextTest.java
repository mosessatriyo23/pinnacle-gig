package com.rplbo.ukdw.todolistfix.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class DateTextTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 27);

    @Test
    void datesAreIndonesianOnAnyComputer() {
        Locale before = Locale.getDefault();
        Locale.setDefault(Locale.US);
        try {
            assertEquals("5 Mei 2027", DateText.date(LocalDate.of(2027, 5, 5)));
            assertEquals("31 Des 2026", DateText.date(LocalDate.of(2026, 12, 31)));
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    void timeIsShownOnlyWhenItWasChosen() {
        assertEquals("27 Des 2026, 17:05", DateText.deadline(TODAY.atTime(17, 5)));
        assertEquals("27 Des 2026", DateText.deadline(DateText.endOf(TODAY)));
        assertEquals("27 Des 2026", DateText.deadline(TODAY.atStartOfDay()), "data lama");
    }

    @Test
    void nearDatesAreAsShortAsPossible() {
        assertEquals("Terlambat", DateText.near(TODAY.minusDays(1), TODAY));
        assertEquals("Hari ini", DateText.near(TODAY, TODAY));
        assertEquals("Besok", DateText.near(TODAY.plusDays(1), TODAY));
        assertEquals("3 Jan", DateText.near(LocalDate.of(2027, 1, 3), TODAY));
        assertEquals("3 Jan 2028", DateText.near(LocalDate.of(2028, 1, 3), TODAY));
    }
}
