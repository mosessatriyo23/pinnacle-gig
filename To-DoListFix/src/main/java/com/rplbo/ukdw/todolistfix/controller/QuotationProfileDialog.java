package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.QuotationProfile;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.stage.Window;

import java.sql.Connection;
import java.sql.SQLException;

/** Form profil penawaran, dibuka dari halaman Akun & privasi dan dari Tinjau Rencana. */
final class QuotationProfileDialog {

    static final String TITLE = "Profil penawaran";
    private static final int MAX_DAYS = 365;

    private final TextField name = input("nameField", "Tercantum sebagai pengirim penawaran");
    private final TextField contact = input("contactField", "WhatsApp atau email");
    private final TextField bank = input("bankField", "Bank, nomor rekening, dan nama pemilik");
    private final TextField terms = input("termsField", "Kapan klien membayar, dan berapa bagiannya");
    private final TextField days = input("daysField", "Hari");
    private final TextField taxName = input("taxNameField", "Kosong = tanpa pajak");
    private final TextField taxPercent = input("taxPercentField", "%");

    private QuotationProfileDialog(QuotationProfile saved) {
        if (saved == null) {
            // Isian awal yang umum; pengguna melihat dan bisa mengubahnya sebelum menyimpan.
            terms.setText("50% di awal, 50% setelah pekerjaan selesai");
            days.setText("14");
            return;
        }
        name.setText(saved.name());
        contact.setText(saved.contact());
        bank.setText(saved.bankAccount());
        terms.setText(saved.paymentTerms());
        days.setText(String.valueOf(saved.validDays()));
        taxName.setText(saved.taxName());
        if (saved.taxPercent() != null) taxPercent.setText(String.valueOf(saved.taxPercent()).replaceAll("\\.0$", "").replace('.', ','));
    }

    /** @return true bila profilnya disimpan. */
    static boolean edit(Window owner, int userId) throws SQLException {
        QuotationProfileDialog form = new QuotationProfileDialog(QuotationProfile.find(userId));
        HBox numbers = new HBox(10, FormDialog.field("Berlaku (hari) *", form.days), FormDialog.field("Nama pajak", form.taxName),
                FormDialog.field("Tarif pajak (%)", form.taxPercent));
        numbers.getChildren().forEach(n -> HBox.setHgrow(n, Priority.ALWAYS));
        return new FormDialog(owner, TITLE, "Dipakai di setiap penawaran untuk klien. Isi pajak hanya bila kamu memungutnya.",
                FormDialog.body(FormDialog.field("Nama atau nama usaha *", form.name), FormDialog.field("Kontak *", form.contact),
                        FormDialog.field("Rekening pembayaran", form.bank), FormDialog.field("Termin pembayaran *", form.terms), numbers))
                .ask("Simpan profil", () -> form.save(userId));
    }

    /** @return pesan kesalahan, atau null bila tersimpan. */
    private String save(int userId) throws SQLException {
        if (text(name) == null) return "Isi nama atau nama usahamu.";
        if (text(contact) == null) return "Isi kontak yang bisa dihubungi klien.";
        if (text(terms) == null) return "Isi termin pembayaran.";
        Double validDays = number(days);
        if (validDays == null || validDays != Math.rint(validDays) || validDays < 1 || validDays > MAX_DAYS) {
            return "Masa berlaku harus 1 sampai " + MAX_DAYS + " hari.";
        }
        if ((text(taxName) == null) != (text(taxPercent) == null)) return "Isi nama pajak dan tarifnya, atau kosongkan keduanya.";
        Double percent = number(taxPercent);
        if (text(taxPercent) != null && (percent == null || !(percent > 0 && percent <= 100))) {
            return "Tarif pajak harus lebih dari 0 dan paling besar 100.";
        }
        try (Connection c = DatabaseUtil.getConnection()) {
            new QuotationProfile(text(name), text(contact), text(bank), text(terms), validDays.intValue(), text(taxName), percent).save(c, userId);
        }
        return null;
    }

    private static String text(TextField field) {
        return field.getText() == null || field.getText().isBlank() ? null : field.getText().trim();
    }

    private static Double number(TextField field) {
        try {
            return text(field) == null ? null : ReviewPlanController.parseNumber(text(field));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static TextField input(String id, String prompt) {
        TextField field = new TextField();
        field.setId(id);
        field.setPromptText(prompt);
        field.setPrefColumnCount(8);
        return field;
    }
}
