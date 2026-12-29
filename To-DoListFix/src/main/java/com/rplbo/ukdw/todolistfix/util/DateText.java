package com.rplbo.ukdw.todolistfix.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Tanggal untuk dibaca pengguna, selalu dalam bahasa Indonesia apa pun bahasa Windows-nya. Tanggal di input
 * dan hasil tool untuk Claude tetap YYYY-MM-DD dan tidak memakai kelas ini.
 */
public final class DateText {

    public static final Locale LOCALE = new Locale("id", "ID");
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", LOCALE);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", LOCALE);
    private static final DateTimeFormatter CHAT = DateTimeFormatter.ofPattern("d MMMM", LOCALE);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", LOCALE);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", LOCALE);
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", LOCALE);
    /** Bentuk tanggal yang boleh diketik; bulan boleh disingkat, huruf besar kecil bebas. */
    private static final List<DateTimeFormatter> TYPED = Stream.of("d MMM uuuu", "d MMMM uuuu", "d/M/uuuu", "d-M-uuuu", "uuuu-M-d")
            .map(p -> new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(p).toFormatter(LOCALE)
                    .withResolverStyle(ResolverStyle.STRICT)).toList(); // 31 Feb ditolak, bukan diam-diam menjadi 28 Feb
    private static final LocalTime END_OF_DAY = LocalTime.of(23, 59);

    private DateText() {}

    /** Deadline tanpa jam berlaku sampai akhir hari itu. */
    public static LocalDateTime endOf(LocalDate date) { return date.atTime(END_OF_DAY); }

    /** "3 Jan 2027". */
    public static String date(LocalDate date) { return DATE.format(date); }

    /** "3 Januari", seperti ditulis di chat. */
    public static String dayAndMonth(LocalDate date) { return CHAT.format(date); }

    /** "Senin, 4 Jan 2027". */
    public static String fullDate(LocalDate date) { return FULL.format(date); }

    /** "Januari 2027". */
    public static String month(YearMonth month) { return MONTH.format(month); }

    /** Tanggal yang diketik pengguna: "3 Jan 2027", "3 Januari 2027", "3/1/2027", "3-1-2027", atau "2027-01-03". */
    public static LocalDate parse(String text) {
        for (DateTimeFormatter format : TYPED) {
            try {
                return LocalDate.parse(text.trim(), format);
            } catch (DateTimeParseException e) {
                // coba bentuk berikutnya
            }
        }
        throw new DateTimeParseException("Tanggal tidak dikenal", text, 0);
    }

    /** "3 Jan 2027, 17:00"; jamnya dihilangkan bila pengguna hanya memilih tanggal (23:59, atau 00:00 di data lama). */
    public static String deadline(LocalDateTime deadline) {
        LocalTime time = deadline.toLocalTime();
        return date(deadline.toLocalDate()) + (time.equals(LocalTime.MIDNIGHT) || time.equals(END_OF_DAY) ? "" : ", " + TIME.format(time));
    }

    /** Sesingkat mungkin: "Terlambat", "Hari ini", "Besok", "3 Jan", atau "3 Jan 2028" bila masih lama. */
    public static String near(LocalDate date, LocalDate today) {
        if (date.isBefore(today)) return "Terlambat";
        if (date.equals(today)) return "Hari ini";
        if (date.equals(today.plusDays(1))) return "Besok";
        return (date.isBefore(today.plusMonths(6)) ? DAY_MONTH : DATE).format(date);
    }
}
