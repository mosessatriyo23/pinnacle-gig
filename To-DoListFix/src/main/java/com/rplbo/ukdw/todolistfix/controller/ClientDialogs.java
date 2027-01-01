package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.AgentText;
import com.rplbo.ukdw.todolistfix.agent.PendingAction;
import com.rplbo.ukdw.todolistfix.agent.PlanValidationException;
import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import com.rplbo.ukdw.todolistfix.dao.KategoriDAOManager;
import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.Gmail;
import com.rplbo.ukdw.todolistfix.util.GmailAccount;
import com.rplbo.ukdw.todolistfix.util.QuotationProfile;
import com.rplbo.ukdw.todolistfix.util.WhatsApp;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Kontak, pesan, dan penawaran yang dibuat sendiri dari halaman proyek, tanpa menjalankan agen. Pesan dan penawaran
 * memakai tool, PIN, dan log aktivitas yang sama dengan usulan agen.
 */
final class ClientDialogs {

    /** Awalan nomor run di log, untuk membedakannya dari rencana agen. */
    static final String RUN_PREFIX = "proyek-";
    /** Dialog tetap terbuka tanpa pesan kesalahan, misalnya karena PIN-nya dibatalkan. */
    private static final String KEEP_OPEN = "";

    private ClientDialogs() {}

    /** @return true bila kontaknya disimpan. */
    static boolean contact(Window owner, int userId, Kategori project) {
        TextField email = input("contactEmail", project.getClientEmail(), "nama@contoh.com");
        TextField phone = input("contactWhatsapp", project.getClientWhatsapp(), "0812-3456-7890");
        return new FormDialog(owner, "Kontak klien", "Untuk proyek \"" + project.getNamaKategori()
                + "\". Hanya tersimpan di komputer ini dan tidak dikirim ke Claude.",
                FormDialog.body(FormDialog.field("Email", email), FormDialog.field("WhatsApp", phone))).ask("Simpan kontak", () -> {
            if (!text(email).isEmpty() && !Gmail.isAddress(text(email))) return "Email tidak sah. Isi satu alamat, misalnya nama@contoh.com.";
            if (!text(phone).isEmpty() && WhatsApp.number(text(phone)) == null) return "Nomor WhatsApp tidak sah. Contohnya 0812-3456-7890.";
            return new KategoriDAOManager().updateKontak(project.getId(), userId, orNull(text(email)), orNull(text(phone)))
                    ? null : "Proyek ini sudah tidak ada.";
        });
    }

    /** @return aksi yang sudah dijalankan, atau null bila pengguna menutup dialognya. */
    static PendingAction message(Window owner, int userId, Kategori project) {
        String client = project.getClientName() == null ? "" : project.getClientName();
        TextField name = input("messageName", client, "mis. Bu Rina");
        TextField subject = input("messageSubject", project.getNamaKategori(), "");
        TextField email = input("messageEmail", project.getClientEmail(), "Kosong = disimpan sebagai draf");
        TextField phone = input("messageWhatsapp", project.getClientWhatsapp(), "Kosong = pilih di WhatsApp");
        TextArea body = new TextArea(client.isEmpty() ? "" : "Halo " + client + ",\n\n");
        body.setId("messageBody");
        body.setWrapText(true);
        body.setPrefRowCount(7);

        GmailAccount gmail = ClientMessage.gmail();
        ObservableValue<String> action = Bindings.createStringBinding(() -> text(email).isEmpty() ? "Simpan draf" : "Kirim email", email.textProperty());
        Label delivery = new Label();
        delivery.setId("messageDelivery");
        delivery.textProperty().bind(Bindings.createStringBinding(() -> !text(email).isEmpty() ? ClientMessage.sending(gmail)
                : gmail == null ? "Untuk mengirim email dari sini, hubungkan Gmail di Pengaturan, tab Email." : "Isi email untuk mengirimnya dari " + gmail.email() + ".",
                email.textProperty()));
        delivery.setWrapText(true);
        delivery.setMinHeight(Region.USE_PREF_SIZE);
        delivery.getStyleClass().add("field-hint");
        delivery.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(delivery, Priority.ALWAYS);
        Button whatsApp = new Button("Buka di WhatsApp");
        whatsApp.setId("messageOpenWhatsapp");
        whatsApp.getStyleClass().add("btn-soft-sky");
        whatsApp.setMinWidth(Region.USE_PREF_SIZE);
        HBox foot = new HBox(12, delivery, whatsApp);
        foot.setAlignment(Pos.CENTER_LEFT);

        FormDialog dialog = new FormDialog(owner, "Tulis pesan", "Untuk proyek \"" + project.getNamaKategori() + "\". Belum ada yang terkirim sebelum kamu menekan kirim."
                + (project.getClientEmail() == null || project.getClientWhatsapp() == null ? " Kontak yang baru kamu isi ikut disimpan di proyek ini." : ""),
                FormDialog.body(row(FormDialog.field("Nama penerima", name), FormDialog.field("Subjek email", subject)),
                        row(FormDialog.field("Email", email), FormDialog.field("WhatsApp", phone)), FormDialog.field("Pesan", body), foot));
        dialog.startAt(client.isEmpty() ? name : body);
        whatsApp.setOnAction(e -> {
            // Subjek hanya untuk email, jadi yang diperiksa cukup pesan dan nomornya.
            if (text(body).isEmpty()) {
                dialog.showProblem("Tulis pesannya dulu.");
            } else if (!text(phone).isEmpty() && WhatsApp.number(text(phone)) == null) {
                dialog.showProblem("Nomor WhatsApp tidak sah. Contohnya 0812-3456-7890.");
            } else {
                ClientMessage.openWhatsApp(input("body", text(body), "to_whatsapp", text(phone)));
                keepNumber(userId, project, text(phone));
                dialog.showSuccess("WhatsApp dibuka di browser. Tekan kirim di sana.");
            }
        });
        return run(dialog, action, "Memproses…", userId, project, () -> {
            if (text(body).isEmpty()) return "Tulis pesannya dulu.";
            return null;
        }, () -> action("draft_client_email", input("to_name", text(name), "subject", text(subject), "to_email", text(email),
                "to_whatsapp", text(phone), "body", text(body))));
    }

    /** @return aksi yang sudah dijalankan, atau null bila pengguna menutup dialognya. */
    static PendingAction quotation(Window owner, int userId, Kategori project) throws SQLException {
        // Tanpa profil, penawarannya tidak punya nama dan kontak pengirim.
        if (QuotationProfile.find(userId) == null && !QuotationProfileDialog.edit(owner, userId)) return null;

        Map<String, Object> item = new LinkedHashMap<>();
        item.put("description", project.getNamaKategori());
        if (project.getFee() != null && project.getFee() > 0) item.put("amount", project.getFee());
        Map<String, Object> input = input("client_name", project.getClientName(), "project_name", project.getNamaKategori(),
                "notes", project.getRevisiKuota() == null || project.getRevisiKuota() == 0 ? null : "Termasuk " + project.getRevisiKuota() + " kali revisi.");
        input.put("items", List.of(item));
        ActionForm form = new ActionForm(PinnacleTools.registry().get("generate_quotation").orElseThrow(), input);
        ScrollPane scroll = new ScrollPane(form);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(Math.min(330, form.estimatedHeight()));
        scroll.getStyleClass().add("list-scroll");

        List<String> errors = new ArrayList<>();
        Map<String, Object> edited = new LinkedHashMap<>();
        FormDialog dialog = new FormDialog(owner, "Buat penawaran", "Nama, rekening, dan pajakmu diisi dari profil penawaran. Filenya disimpan di komputer ini.", scroll);
        return run(dialog, new SimpleStringProperty("Buat penawaran"), "Membuat penawaran…", userId, project, () -> {
            errors.clear();
            edited.clear();
            edited.putAll(form.read(errors));
            return errors.isEmpty() ? null : String.join("\n", errors);
        }, () -> action("generate_quotation", edited));
    }

    /** Membuka WhatsApp tidak menjalankan aksi apa pun, jadi nomor yang belum ada di proyek disimpan di sini. */
    private static void keepNumber(int userId, Kategori project, String number) {
        if (number.isEmpty()) return;
        try {
            KategoriDAOManager projects = new KategoriDAOManager();
            // Dibaca ulang: emailnya bisa baru saja tersimpan oleh pengiriman yang gagal di dialog yang sama.
            Kategori now = projects.findKategori(project.getId(), userId);
            if (now != null && now.getClientWhatsapp() == null) projects.updateKontak(now.getId(), userId, now.getClientEmail(), number);
        } catch (SQLException e) {
            AppLog.error("Nomor WhatsApp klien tidak tersimpan", e);
        }
    }

    private interface Check { String problem(); }

    private interface Draft { PendingAction action(); }

    /** Memeriksa isian, meminta PIN, lalu menjalankannya di latar. Bila gagal, dialog dan isiannya tetap ada. */
    private static PendingAction run(FormDialog dialog, ObservableValue<String> label, String busy, int userId, Kategori project, Check check, Draft draft) {
        PendingAction[] current = new PendingAction[1];
        boolean done = dialog.askWhile(label, busy, () -> {
            String problem = check.problem();
            if (problem != null) return problem;
            PendingAction action = current[0] = draft.action();
            action.approve();
            List<String> problems = AgentSession.executor().validate(List.of(action), userId);
            if (!problems.isEmpty()) return withoutNumber(problems.get(0));
            return PinDialog.approve(dialog.window(), userId, warning(action)) ? null : KEEP_OPEN;
        }, () -> {
            PendingAction action = current[0];
            try {
                AgentSession.executor().execute(RUN_PREFIX + UUID.randomUUID().toString().substring(0, 8), List.of(action), userId, true,
                        project.getId());
            } catch (PlanValidationException e) {
                return withoutNumber(e.problems().get(0));
            }
            return action.status() == PendingAction.Status.EXECUTED ? null : AgentText.readable(action.result());
        });
        return done ? current[0] : null;
    }

    private static String warning(PendingAction action) {
        Object address = action.input().get("to_email");
        return address != null ? PinDialog.sending(List.of(address.toString())) : action.summary() + ". ";
    }

    /** "#1 Penawaran harga: Isi nominalnya." -> "Isi nominalnya."; di sini hanya ada satu aksi. */
    private static String withoutNumber(String problem) { return problem.substring(problem.indexOf(": ") + 2); }

    private static PendingAction action(String tool, Map<String, Object> input) {
        return new PendingAction(1, PinnacleTools.registry().get(tool).orElseThrow(), input, "");
    }

    /** Isian yang kosong tidak ikut, sama seperti di {@link ActionForm}. */
    private static Map<String, Object> input(String... pairs) {
        Map<String, Object> input = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) if (pairs[i + 1] != null && !pairs[i + 1].isBlank()) input.put(pairs[i], pairs[i + 1]);
        return input;
    }

    private static TextField input(String id, String value, String prompt) {
        TextField field = new TextField(value == null ? "" : value);
        field.setId(id);
        field.setPromptText(prompt);
        return field;
    }

    private static Node row(VBox... fields) {
        HBox row = new HBox(12, fields);
        for (VBox field : fields) {
            field.setPrefWidth(240);
            HBox.setHgrow(field, Priority.ALWAYS);
        }
        return row;
    }

    private static String text(TextInputControl field) { return field.getText() == null ? "" : field.getText().trim(); }

    private static String orNull(String text) { return text.isEmpty() ? null : text; }
}
