package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.skin.DatePickerSkin;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** N-21: kolom dan kalender tanggal berbahasa Indonesia, apa pun bahasa Windows-nya. */
class DatePickerTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 30);

    @TempDir
    Path tmp;
    private final Locale original = Locale.getDefault();

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        Locale.setDefault(Locale.US);
        useTemporaryDatabase(tmp);
    }

    @AfterEach
    void tearDown() {
        Locale.setDefault(original);
        SessionHelper.setCurrentUser(-1);
    }

    @Test
    void bothTaskFormsShowAndReadIndonesianDates() throws Exception {
        for (String[] form : new String[][]{{"tambahtugas", "pickDL"}, {"edittugas", "deadlineDateEditPicker"}}) {
            fx(() -> {
                DatePicker picker = load(form[0]).node(form[1]);
                picker.setValue(DATE);
                assertEquals("30 Des 2026", picker.getEditor().getText(), form[0]);
                for (String typed : List.of("30 Des 2026", "30 desember 2026", "30/12/2026", "30-12-2026", "2026-12-30")) {
                    assertEquals(DATE, picker.getConverter().fromString(typed), typed);
                }
                assertNull(picker.getConverter().fromString(" "));
                return null;
            });
        }
    }

    @Test
    void theCalendarPopupIsIndonesian() throws Exception {
        ToDoListApplication.useIndonesianFormats();
        List<String> header = fx(() -> {
            Screen s = load("tambahtugas");
            Stage stage = new Stage();
            stage.setScene(s.root().getScene());
            stage.show();
            DatePicker picker = s.node("pickDL");
            picker.setValue(DATE);
            picker.show();
            Node popup = ((DatePickerSkin) picker.getSkin()).getPopupContent();
            popup.applyCss();
            List<String> texts = popup.lookupAll(".label").stream().map(n -> ((Label) n).getText()).toList();
            picker.hide();
            stage.hide();
            return texts;
        });
        assertTrue(header.contains("Desember"), header.toString());
    }
}
