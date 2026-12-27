package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.model.Task;
import com.rplbo.ukdw.todolistfix.util.DateText;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Isian form tugas dan aturannya, dipakai bersama oleh form tambah dan form edit.
 *
 * @param adaProyek pengguna punya proyek untuk dipilih
 */
record TaskForm(String judul, String deskripsi, LocalDate tanggal, Kategori proyek, boolean adaProyek,
                String estimasi, boolean prioritas) {

    enum Field { JUDUL, DEADLINE, PROYEK, ESTIMASI }

    /** Isian yang harus diperbaiki, dengan pesan untuk pengguna. */
    static final class InvalidException extends Exception {
        private final Field field;

        InvalidException(Field field, String message) {
            super(message);
            this.field = field;
        }

        Field field() { return field; }
    }

    /**
     * Memindahkan isian ke {@code task} bila semuanya sah; bila tidak, task tidak berubah. Tugas lama yang
     * memang tanpa deadline atau proyek tetap bisa disimpan tanpa mengisinya.
     */
    void applyTo(Task task) throws InvalidException {
        boolean baru = task.getId() == 0;
        if (judul == null || judul.isBlank()) {
            throw new InvalidException(Field.JUDUL, "Judul tugas harus diisi.");
        }
        if (tanggal == null && (baru || task.getDeadline() != null)) {
            throw new InvalidException(Field.DEADLINE, "Deadline harus dipilih.");
        }
        if (proyek == null && adaProyek && (baru || task.getKategoriId() != null)) {
            throw new InvalidException(Field.PROYEK, "Pilih proyek untuk tugas ini.");
        }
        Double jam;
        try {
            jam = Task.parseEstimasiJam(estimasi);
        } catch (NumberFormatException e) {
            throw new InvalidException(Field.ESTIMASI, "Estimasi harus angka jam antara 0 dan 200, mis. 3 atau 2,5.");
        }
        task.setJudul(judul.trim());
        task.setDeskripsi(deskripsi == null ? "" : deskripsi.trim());
        task.setDeadline(deadlineFor(task.getDeadline()));
        task.setKategoriId(proyek == null ? null : proyek.getId());
        task.setNamaKategori(proyek == null ? null : proyek.getNamaKategori());
        task.setPrioritas(prioritas);
        task.setEstimasiJam(jam);
    }

    /** Jam yang sudah tersimpan dipertahankan selama tanggalnya tidak diganti. */
    private LocalDateTime deadlineFor(LocalDateTime saved) {
        if (tanggal == null) return null;
        return saved != null && saved.toLocalDate().equals(tanggal) ? saved : DateText.endOf(tanggal);
    }
}
