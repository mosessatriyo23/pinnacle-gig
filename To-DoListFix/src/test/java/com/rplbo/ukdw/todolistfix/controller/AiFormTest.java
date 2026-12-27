package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.dao.KategoriDAOManager;
import com.rplbo.ukdw.todolistfix.agent.ClaudeClientFactory;
import com.rplbo.ukdw.todolistfix.util.AiException;
import com.rplbo.ukdw.todolistfix.util.AiService;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Hanya jawaban AI yang sukses boleh mengisi form. */
class AiFormTest {

    @TempDir
    Path tmp;

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
    }

    @AfterEach
    void tearDown() {
        AiService.useTransportForTests(null);
        SessionHelper.setCurrentUser(-1);
    }

    private Screen projectForm() throws Exception {
        return fx(() -> {
            Screen s = load("formkategori");
            s.<FormKategoriController>controller().initData(new KategoriDAOManager(), null, null);
            s.<TextField>node("txtNamaKategori").setText("Branding Kopi Senja");
            s.<Button>node("btnAiKategori").fire();
            return s;
        });
    }

    @Test
    void failedSuggestionNeverBecomesTheProjectDescription() throws Exception {
        assertTrue(failedSuggestion(new AiException(ClaudeClientFactory.NOT_SET, null)).contains("AI belum aktif"));
        String technical = failedSuggestion(new IllegalStateException("Kredensial Claude belum diatur. Set ANTHROPIC_API_KEY"));
        assertFalse(technical.contains("ANTHROPIC_API_KEY"), technical);
    }

    private String failedSuggestion(RuntimeException failure) throws Exception {
        AiService.useTransportForTests(prompt -> { throw failure; });
        Screen s = projectForm();
        Button ai = s.node("btnAiKategori");
        waitFor("AI selesai", () -> !ai.isDisabled());
        assertEquals("", s.<TextArea>node("txtDeskripsi").getText());
        return s.<Label>node("lblAiKategori").getText();
    }

    @Test
    void successfulSuggestionFillsAnEmptyDescription() throws Exception {
        AiService.useTransportForTests(prompt -> "Identitas visual untuk Kopi Senja.");
        Screen s = projectForm();
        Button ai = s.node("btnAiKategori");
        waitFor("AI selesai", () -> !ai.isDisabled());
        assertEquals("Identitas visual untuk Kopi Senja.", s.<TextArea>node("txtDeskripsi").getText());
    }

    private Screen taskForm(boolean priority) throws Exception {
        return fx(() -> {
            Screen s = load("tambahtugas");
            s.<TextField>node("txtJudulTugas").setText("Sketsa logo");
            s.<CheckBox>node("chkPrioritas").setSelected(priority);
            return s;
        });
    }

    private void analyze(Screen s) throws Exception {
        Button ai = s.node("btnAiSuggest");
        fx(() -> { ai.fire(); return null; });
        waitFor("AI selesai", () -> !ai.isDisabled());
    }

    @Test
    void prioritySuggestionCannotBeAppliedUntilThereIsAValidOne() throws Exception {
        Screen s = taskForm(true);
        Button apply = s.node("btnAiApplyPriority");
        assertTrue(apply.isDisabled(), "belum ada saran");

        AiService.useTransportForTests(prompt -> { throw new RuntimeException("putus"); });
        analyze(s);
        fx(() -> { apply.fire(); return null; });
        assertTrue(apply.isDisabled(), "AI gagal");
        assertTrue(s.<CheckBox>node("chkPrioritas").isSelected(), "centang pengguna tidak berubah");
    }

    @Test
    void validPrioritySuggestionIsApplied() throws Exception {
        Screen s = taskForm(false);
        AiService.useTransportForTests(prompt -> prompt.contains("PRIORITAS")
                ? "PRIORITAS - deadline tidak bisa mundur." : "Mulai dari sketsa kasar.");
        analyze(s);
        Button apply = s.node("btnAiApplyPriority");
        assertFalse(apply.isDisabled());
        fx(() -> { apply.fire(); return null; });
        assertTrue(s.<CheckBox>node("chkPrioritas").isSelected());
    }
}
