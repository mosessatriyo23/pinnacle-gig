package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.Accounts;
import com.rplbo.ukdw.todolistfix.util.PinService;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.PasswordField;
import javafx.stage.Window;

import java.sql.SQLException;

/** Dialog PIN: menyetujui aksi untuk klien, membuat PIN pertama, dan mengganti PIN dengan password akun. */
final class PinDialog {

    private static final String DIGITS = "PIN harus " + PinService.LENGTH + " digit angka.";

    private PinDialog() {}

    /** Minta PIN, atau buat dulu bila belum ada. @return true bila disetujui. */
    static boolean approve(Window owner, int userId) throws SQLException {
        return PinService.hasPin(userId) ? enter(owner, userId) : create(owner, userId);
    }

    private static boolean enter(Window owner, int userId) throws SQLException {
        PasswordField pin = field("pinField", "PIN " + PinService.LENGTH + " digit");
        Hyperlink forgot = new Hyperlink("Lupa PIN?");
        forgot.setId("forgotPin");
        forgot.getStyleClass().add("link");
        FormDialog dialog = new FormDialog(owner, "Masukkan PIN", "Rencana ini berisi aksi eksternal (dokumen untuk klien). Masukkan PIN "
                + PinService.LENGTH + " digit untuk menyetujuinya.", FormDialog.body(pin, forgot));
        forgot.setOnAction(e -> {
            if (!change(dialog.window(), userId, "Lupa PIN")) return;
            pin.clear();
            dialog.showSuccess("PIN baru tersimpan. Masukkan PIN barumu untuk melanjutkan.");
            pin.requestFocus();
        });
        if (!PinService.lockedFor(userId).isZero()) dialog.showProblem(PinService.rejection(userId));
        return dialog.ask("Setujui & jalankan", () -> {
            if (!PinService.isValidFormat(pin.getText())) return DIGITS;
            if (PinService.verify(userId, pin.getText())) return null;
            pin.clear();
            return PinService.rejection(userId);
        });
    }

    private static boolean create(Window owner, int userId) {
        PasswordField pin = field("pinField", "PIN baru, " + PinService.LENGTH + " digit");
        PasswordField repeat = field("repeatField", "Ulangi PIN");
        return new FormDialog(owner, "Buat PIN persetujuan", "PIN dipakai setiap kali agen ingin membuat dokumen untuk klien. Buat "
                + PinService.LENGTH + " digit angka.", FormDialog.body(pin, repeat))
                .ask("Simpan PIN & jalankan", () -> save(userId, pin, repeat));
    }

    /** Mengganti PIN, atau membuat yang pertama, setelah password akun diperiksa. Kunci PIN ikut terbuka. */
    static boolean change(Window owner, int userId, String title) {
        PasswordField password = field("passwordField", "Password akun");
        PasswordField pin = field("pinField", PinService.LENGTH + " digit angka");
        PasswordField repeat = field("repeatField", "Ulangi PIN baru");
        return new FormDialog(owner, title, "Masukkan password akunmu, lalu buat PIN baru.", FormDialog.body(
                FormDialog.field("Password akun", password), FormDialog.field("PIN baru", pin), FormDialog.field("Ulangi PIN baru", repeat)))
                .ask("Simpan PIN baru", () -> {
                    if (password.getText().isEmpty()) return "Isi password akunmu.";
                    // PIN diperiksa dulu supaya salah ketik di sini tidak menghabiskan percobaan password.
                    String problem = problem(pin, repeat);
                    if (problem != null) return problem;
                    Accounts.Check owned = Accounts.confirm(userId, password.getText());
                    if (owned.user() == null) return owned.problem("Password akun salah.");
                    return save(userId, pin, repeat);
                });
    }

    private static String save(int userId, PasswordField pin, PasswordField repeat) throws SQLException {
        String problem = problem(pin, repeat);
        if (problem == null) PinService.setPin(userId, pin.getText());
        return problem;
    }

    private static String problem(PasswordField pin, PasswordField repeat) {
        if (!PinService.isValidFormat(pin.getText())) return DIGITS;
        return pin.getText().equals(repeat.getText()) ? null : "Kedua PIN belum sama.";
    }

    private static PasswordField field(String id, String prompt) {
        PasswordField field = new PasswordField();
        field.setId(id);
        field.setPromptText(prompt);
        field.setAccessibleText(prompt);
        return field;
    }
}
