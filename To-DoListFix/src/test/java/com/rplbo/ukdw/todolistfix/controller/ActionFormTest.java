package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.AgentTool;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Isi dokumen untuk klien harus terlihat dan bisa diedit sebelum disetujui dengan PIN. */
class ActionFormTest {

    @TempDir
    Path tmp;

    @AfterEach
    void tearDown() {
        AgentSession.clear();
        SessionHelper.setCurrentUser(-1);
    }

    private static AgentTool tool(String name) {
        return PinnacleTools.registry().get(name).orElseThrow();
    }

    private static Map<String, Object> quotation() {
        return Map.of("client_name", "Kopi Senja", "project_name", "Branding", "valid_until", "2027-02-01",
                "notes", "Termin 50% di awal",
                "items", List.of(Map.of("description", "Logo", "amount", 1_200_000), Map.of("description", "5 feed IG", "amount", 800_000)));
    }

    private static <T extends Node> List<T> all(Parent root, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Node n : root.getChildrenUnmodifiable()) {
            if (type.isInstance(n)) found.add(type.cast(n));
            if (n instanceof Parent p) found.addAll(all(p, type));
        }
        return found;
    }

    @Test
    void amountsAreReadTheIndonesianWay() {
        assertEquals(OptionalDouble.of(1_500_000), QuotationItemsEditor.parseAmount("1.500.000"));
        assertEquals(OptionalDouble.of(1_500_000), QuotationItemsEditor.parseAmount("Rp 1500000"));
        for (String bad : new String[]{"", null, "-500.000", "0", "gratis", "1,000,000", "NaN"}) {
            assertEquals(OptionalDouble.empty(), QuotationItemsEditor.parseAmount(bad), bad);
        }
    }

    @Test
    void quotationItemsCanBeEditedAddedAndRemoved() throws Exception {
        requireToolkit();
        fx(() -> {
            ActionForm form = new ActionForm(tool("generate_quotation"), quotation());
            QuotationItemsEditor items = (QuotationItemsEditor) form.control("items");
            List<TextField> fields = all(items, TextField.class);
            assertEquals("1.200.000", fields.get(1).getText());
            fields.get(1).setText("1.500.000");
            List<Button> buttons = all(items, Button.class);
            buttons.get(1).fire();                       // hapus "5 feed IG"
            buttons.get(buttons.size() - 1).fire();      // tambah item
            fields = all(items, TextField.class);
            fields.get(2).setText("Panduan merek");
            fields.get(3).setText("500000");
            assertTrue(all(items, Label.class).stream().anyMatch(l -> l.getText().equals("Total Rp2.000.000")));

            List<String> errors = new ArrayList<>();
            Map<String, Object> input = form.read(errors);
            assertEquals(List.of(), errors);
            assertEquals(List.of(Map.of("description", "Logo", "amount", 1_500_000L),
                    Map.of("description", "Panduan merek", "amount", 500_000L)), input.get("items"));
            assertEquals("Termin 50% di awal", input.get("notes"));

            fields.get(3).setText("-500000");
            form.read(errors);
            assertEquals(1, errors.size(), errors.toString());
            assertTrue(errors.get(0).startsWith("Item 2"), errors.get(0));
            return null;
        });
    }

    /** Pengguna memilih tanggal biasa; tool tetap menerima YYYY-MM-DD beserta jam yang diusulkan agen. */
    @Test
    void datesAreChosenNotTypedAsCodeAndTheTaskIdStaysHidden() throws Exception {
        requireToolkit();
        fx(() -> {
            ActionForm form = new ActionForm(tool("reschedule_task"),
                    Map.of("task_id", 5, "new_deadline", "2027-01-22T17:00", "reason", "minggu penuh"));
            assertNull(form.control("task_id"));
            assertEquals(List.of("Deadline baru *", "Alasan *"), all(form, Label.class).stream()
                    .filter(l -> l.getStyleClass().contains("field-label")).map(Label::getText).toList());
            DatePicker picker = (DatePicker) form.control("new_deadline");
            assertEquals("22 Jan 2027", picker.getEditor().getText());

            List<String> errors = new ArrayList<>();
            picker.getEditor().setText("25/1/2027");
            assertEquals(Map.of("task_id", 5, "new_deadline", "2027-01-25T17:00", "reason", "minggu penuh"), form.read(errors));
            assertEquals(List.of(), errors);

            picker.getEditor().setText("31 Feb 2027");
            form.read(errors);
            assertEquals(List.of("Deadline baru harus berupa tanggal, misalnya 3 Jan 2027."), errors);
            return null;
        });
    }

    @Test
    void reviewCardsShowTheWholeDocument() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
        List<String> texts = fx(() -> {
            PendingAction quote = new PendingAction(1, tool("generate_quotation"), quotation(), "Penawaran");
            PendingAction email = new PendingAction(2, tool("draft_client_email"),
                    Map.of("to_name", "Mbak Rina", "subject", "Penawaran", "body", "Halo Mbak Rina, terlampir penawarannya."), "Draf email");
            AgentSession.finishRun(AgentSession.startRun(), new AgentRunResult("r1", AgentRunResult.Status.COMPLETED, "ok",
                    List.of(quote, email), 1, 2, 10, null));
            Screen s = load("reviewplan");
            return all(s.<Parent>node("actionList"), Label.class).stream().map(Label::getText).toList();
        });
        for (String expected : List.of("Logo", "Rp1.200.000", "5 feed IG", "Rp800.000", "Total", "Rp2.000.000",
                "Berlaku sampai: 1 Feb 2027", "Catatan: Termin 50% di awal", "Halo Mbak Rina, terlampir penawarannya.")) {
            assertTrue(texts.contains(expected), expected + " tidak tampil: " + texts);
        }
    }
}
