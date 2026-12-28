package com.rplbo.ukdw.todolistfix.agent.tools;

import com.rplbo.ukdw.todolistfix.agent.InputProblem;
import com.rplbo.ukdw.todolistfix.agent.ToolInputs;
import com.rplbo.ukdw.todolistfix.util.DateText;
import com.rplbo.ukdw.todolistfix.util.QuotationProfile;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.list;
import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.optStr;
import static com.rplbo.ukdw.todolistfix.agent.ToolInputs.str;
import static com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools.rupiah;

/**
 * Isi satu penawaran: usulan agen digabung dengan profil pengguna. Ringkasan, pratinjau di Tinjau Rencana, dan
 * dokumennya memakai kelas ini, jadi yang disetujui pengguna sama dengan yang diterima klien.
 *
 * @param validUntil   null hanya bila agen tidak mengisinya dan profil belum ada; begitu juga {@code paymentTerms}
 * @param profile      null bila pengguna belum mengisinya
 */
public record Quotation(String client, String project, List<Item> items, LocalDate date, LocalDate validUntil,
                        String paymentTerms, String notes, QuotationProfile profile) {

    public record Item(String description, double amount) {}

    public static Quotation of(Map<String, Object> in, QuotationProfile profile, LocalDate today) {
        LocalDate validUntil = optStr(in, "valid_until") != null ? ToolInputs.date(in, "valid_until")
                : profile != null ? today.plusDays(profile.validDays()) : null;
        String terms = optStr(in, "payment_terms");
        return new Quotation(str(in, "client_name"), str(in, "project_name"), items(in), today, validUntil,
                terms == null && profile != null ? profile.paymentTerms() : terms, optStr(in, "notes"), profile);
    }

    private static List<Item> items(Map<String, Object> in) {
        List<Item> out = new ArrayList<>();
        for (Object o : list(in, "items")) {
            if (!(o instanceof Map<?, ?> m) || !(m.get("amount") instanceof Number) || m.get("description") == null) {
                throw new InputProblem("Setiap item butuh 'description' dan 'amount' (angka).", "Setiap item butuh keterangan dan harga.");
            }
            String description = m.get("description").toString();
            if (description.isBlank()) throw new InputProblem("Setiap item butuh 'description'.", "Setiap item butuh keterangan.");
            double amount = ((Number) m.get("amount")).doubleValue();
            if (!(amount > 0) || Double.isInfinite(amount)) {
                throw new InputProblem("Nominal item '" + description + "' harus lebih dari 0.", "Harga \"" + description + "\" harus lebih dari 0.");
            }
            out.add(new Item(description, amount));
        }
        if (out.isEmpty()) throw new InputProblem("'items' tidak boleh kosong.", "Rincian harga tidak boleh kosong.");
        return out;
    }

    public double subtotal() { return items.stream().mapToDouble(Item::amount).sum(); }

    /** Pajak dari profil pengguna dalam Rupiah bulat, atau 0 bila tidak dipakai. */
    public double tax() { return taxLabel() == null ? 0 : Math.rint(subtotal() * profile.taxPercent() / 100); }

    public String taxLabel() { return profile == null ? null : profile.taxLabel(); }

    public double total() { return subtotal() + tax(); }

    String summary() {
        return "Penawaran untuk " + client + " (" + project + "), total " + rupiah(total())
                + (taxLabel() == null ? "" : " termasuk " + taxLabel());
    }

    /** Dokumen lengkap yang bisa langsung dikirim, atau dicetak ke PDF dari browser. */
    String html(String number) {
        StringBuilder rows = new StringBuilder();
        for (Item item : items) rows.append(row("", item.description(), item.amount()));
        if (taxLabel() != null) rows.append(row(" class=sub", "Subtotal", subtotal())).append(row(" class=sub", taxLabel(), tax()));
        rows.append(row(" class=total", "Total", total()));
        return "<!DOCTYPE html>\n<html lang=\"id\"><head><meta charset=\"utf-8\"><title>Penawaran " + number + "</title><style>"
                + "@page{size:A4;margin:18mm}"
                + "body{font:15px/1.5 'Segoe UI',Arial,sans-serif;color:#1e293b;max-width:720px;margin:40px auto;padding:0 16px;overflow-wrap:anywhere}"
                + "header{display:flex;justify-content:space-between;gap:24px;border-bottom:2px solid #1e293b;padding-bottom:16px}"
                + "h1{font-size:22px;margin:0}h2{font-size:14px;margin:24px 0 4px}p{margin:0;white-space:pre-line}"
                + "header div:last-child{text-align:right}dl{display:grid;grid-template-columns:auto 1fr;gap:4px 24px;margin:20px 0}dt{color:#64748b}dd{margin:0}"
                + "table{width:100%;border-collapse:collapse}td,th{padding:8px 0;border-bottom:1px solid #cbd5e1;text-align:left;vertical-align:top}"
                + "td+td,th+th{text-align:right;white-space:nowrap;padding-left:24px}.sub td{border:0;padding:4px 0}.total td{border:0;font-weight:bold;font-size:17px}"
                + "@media print{body{margin:0;padding:0;max-width:none}}"
                + "</style></head><body><header><div><h1>" + esc(profile.name()) + "</h1><p>" + esc(profile.contact()) + "</p></div>"
                + "<div><h1>Penawaran Harga</h1><p>" + number + "</p></div></header><dl>"
                + detail("Untuk", client) + detail("Proyek", project) + detail("Tanggal", DateText.date(date))
                + detail("Berlaku sampai", DateText.date(validUntil))
                + "</dl><table><tr><th>Pekerjaan</th><th>Harga</th></tr>" + rows + "</table>"
                + section("Termin pembayaran", paymentTerms) + section("Pembayaran ke", profile.bankAccount()) + section("Catatan", notes)
                + "</body></html>\n";
    }

    private static String row(String attributes, String label, double amount) {
        return "<tr" + attributes + "><td>" + esc(label) + "</td><td>" + rupiah(amount) + "</td></tr>";
    }

    private static String detail(String label, String value) { return "<dt>" + label + "</dt><dd>" + esc(value) + "</dd>"; }

    private static String section(String title, String text) {
        return text == null ? "" : "<h2>" + title + "</h2><p>" + esc(text) + "</p>";
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
