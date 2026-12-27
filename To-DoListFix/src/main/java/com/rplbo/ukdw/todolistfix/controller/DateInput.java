package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.DateText;
import javafx.scene.control.DatePicker;
import javafx.util.StringConverter;

import java.time.LocalDate;

/** Kolom tanggal yang menampilkan dan menerima tanggal berbahasa Indonesia. */
final class DateInput {

    private DateInput() {}

    static void prepare(DatePicker picker) {
        picker.setConverter(new StringConverter<>() {
            @Override
            public String toString(LocalDate date) { return date == null ? "" : DateText.date(date); }

            @Override
            public LocalDate fromString(String text) { return text == null || text.isBlank() ? null : DateText.parse(text); }
        });
    }
}
