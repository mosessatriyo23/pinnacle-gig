package com.rplbo.ukdw.todolistfix.util;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Identitas freelancer dan ketentuan bakunya di dokumen penawaran. Semuanya diisi pengguna, termasuk pajak:
 * aplikasi dan agen tidak pernah menebak tarif.
 *
 * @param bankAccount boleh null
 * @param taxName     null bila penawaran tidak memakai pajak; begitu juga {@code taxPercent}
 */
public record QuotationProfile(String name, String contact, String bankAccount, String paymentTerms, int validDays,
                               String taxName, Double taxPercent) {

    /** @return profil akun ini, atau null bila belum diisi. */
    public static QuotationProfile find(Connection c, int userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT name, contact, bank_account, payment_terms, valid_days, tax_name, tax_percent "
                + "FROM quotation_profile WHERE user_id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                return new QuotationProfile(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getInt(5),
                        rs.getString(6), rs.getObject(7) == null ? null : rs.getDouble(7));
            }
        }
    }

    public static QuotationProfile find(int userId) throws SQLException {
        try (Connection c = DatabaseUtil.getConnection()) {
            return find(c, userId);
        }
    }

    public void save(Connection c, int userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO quotation_profile "
                + "(user_id, name, contact, bank_account, payment_terms, valid_days, tax_name, tax_percent) VALUES (?, ?, ?, ?, ?, ?, ?, ?) "
                + "ON CONFLICT(user_id) DO UPDATE SET name = excluded.name, contact = excluded.contact, bank_account = excluded.bank_account, "
                + "payment_terms = excluded.payment_terms, valid_days = excluded.valid_days, tax_name = excluded.tax_name, "
                + "tax_percent = excluded.tax_percent")) {
            Object[] values = {userId, name, contact, bankAccount, paymentTerms, validDays, taxName, taxPercent};
            for (int i = 0; i < values.length; i++) ps.setObject(i + 1, values[i]);
            ps.executeUpdate();
        }
    }

    /** Nomor penawaran berikutnya untuk akun ini, misalnya Q-20270104-007. Urutannya tidak pernah mengulang. */
    public static String nextNumber(Connection c, int userId, LocalDate date) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE quotation_profile SET last_number = last_number + 1 WHERE user_id = ? RETURNING last_number")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Profil penawaran tidak ada");
                return "Q-" + date.format(DateTimeFormatter.BASIC_ISO_DATE) + "-" + String.format("%03d", rs.getInt(1));
            }
        }
    }

    /** Misalnya "PPN 11%", atau null bila tanpa pajak. */
    public String taxLabel() {
        if (taxPercent == null) return null;
        NumberFormat f = NumberFormat.getNumberInstance(DateText.LOCALE);
        f.setMaximumFractionDigits(2);
        return taxName + " " + f.format(taxPercent) + "%";
    }
}
