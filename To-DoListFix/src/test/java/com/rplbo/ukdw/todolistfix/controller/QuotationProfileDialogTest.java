package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.FxTestSupport.Screen;
import com.rplbo.ukdw.todolistfix.agent.AgentRunResult;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.util.QuotationProfile;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.*;
import static com.rplbo.ukdw.todolistfix.controller.FormDialogs.*;
import static org.junit.jupiter.api.Assertions.*;

/** F-27: mengisi profil penawaran dari Tinjau Rencana dan dari halaman Pengaturan. */
class QuotationProfileDialogTest {

    @TempDir
    Path tmp;
    private boolean started;

    @BeforeEach
    void setUp() throws Exception {
        requireToolkit();
        useTemporaryDatabase(tmp);
        started = true;
    }

    @AfterEach
    void tearDown() throws Exception {
        AgentSession.clear();
        SessionHelper.setCurrentUser(-1);
        if (started) fx(() -> { List.copyOf(Window.getWindows()).forEach(Window::hide); return null; });
    }

    private static Screen show(String name) throws Exception {
        return fx(() -> {
            Screen s = load(name);
            Stage stage = new Stage();
            stage.setScene(s.root().getScene());
            stage.setOpacity(0);
            stage.show();
            return s;
        });
    }

    private static Button button(Screen s, String text) {
        for (Node n : s.root().lookupAll(".button")) if (n instanceof Button b && text.equals(b.getText())) return b;
        return null;
    }

    @Test
    void theReviewScreenAsksForTheProfileThenShowsTheFinalDocument() throws Exception {
        PendingAction quote = new PendingAction(1, PinnacleTools.registry().get("generate_quotation").orElseThrow(),
                Map.of("client_name", "Kopi Senja", "project_name", "Branding",
                        "items", List.of(Map.of("description", "Logo", "amount", 2_000_000))), "Penawaran");
        fx(() -> AgentSession.finishRun(AgentSession.startRun(), new AgentRunResult("r1", AgentRunResult.Status.COMPLETED, "ok",
                List.of(quote), 1, 1, 10, null)));
        Screen page = show("reviewplan");
        assertTrue(fx(() -> page.<Button>node("btnExecute").isDisabled()), "tanpa profil, penawaran belum bisa dibuat");
        assertTrue(fx(() -> DashboardTest.text(page.node("problemBox"))).contains("Isi profil penawaran dulu"));

        Platform.runLater(() -> button(page, "Isi profil penawaran").fire());
        DialogPane dialog = dialog(QuotationProfileDialog.TITLE);
        assertTrue(fx(() -> dialog.getScene().getWindow().getHeight()) <= 576, "dialog muat di layar terkecil");
        assertEquals(List.of(), fx(() -> cutOffTexts(dialog)));
        assertEquals("Isi nama atau nama usahamu.", submit(dialog));
        assertEquals("Isi kontak yang bisa dihubungi klien.", submit(dialog, "nameField", "Studio Rina"));
        assertEquals("Masa berlaku harus 1 sampai 365 hari.", submit(dialog, "contactField", "rina@example.com", "daysField", "0"));
        assertEquals("Isi nama pajak dan tarifnya, atau kosongkan keduanya.", submit(dialog, "daysField", "14", "taxNameField", "Pajak Uji"));
        for (String wrong : List.of("0", "101", "sebelas", "NaN")) {
            assertEquals("Tarif pajak harus lebih dari 0 dan paling besar 100.", submit(dialog, "taxPercentField", wrong), wrong);
        }
        assertNull(QuotationProfile.find(1), "isian yang salah tidak tersimpan");
        fx(() -> { ((TextField) dialog.lookup("#taxPercentField")).setText("2,5"); return null; });
        Platform.runLater(() -> FormDialogs.button(dialog, javafx.scene.control.ButtonBar.ButtonData.OK_DONE).fire());
        waitFor("rencana siap", () -> !page.<Button>node("btnExecute").isDisabled());

        String preview = fx(() -> DashboardTest.text(page.node("actionList")));
        for (String part : List.of("Subtotal", "Pajak Uji 2,5%", "Rp50.000", "Rp2.050.000", "Berlaku sampai: ",
                "Termin pembayaran: 50% di awal", "Dari: Studio Rina, rina@example.com", "Ubah profil penawaran")) {
            assertTrue(preview.contains(part), part + " tidak tampil: " + preview);
        }
    }

    @Test
    void theSettingsPageShowsAndChangesTheProfile() throws Exception {
        fillQuotationProfile();
        Screen page = show("pengaturan");
        assertTrue(fx(() -> DashboardTest.text(page.root())).contains("atas nama Studio Rina (rina@example.com), berlaku 14 hari, dengan Pajak Uji 2,5%"));

        Platform.runLater(() -> page.<Button>node("btnQuotation").fire());
        DialogPane dialog = dialog(QuotationProfileDialog.TITLE);
        assertEquals("2,5", fx(() -> ((TextField) dialog.lookup("#taxPercentField")).getText()));
        fx(() -> {
            for (String id : List.of("#taxNameField", "#taxPercentField")) ((TextField) dialog.lookup(id)).clear();
            return null;
        });
        Platform.runLater(() -> FormDialogs.button(dialog, javafx.scene.control.ButtonBar.ButtonData.OK_DONE).fire());
        waitFor("profil tersimpan", () -> DashboardTest.text(page.root()).contains("berlaku 14 hari, tanpa pajak"));
        assertNull(QuotationProfile.find(1).taxPercent());
    }
}
