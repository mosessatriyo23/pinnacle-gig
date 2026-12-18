package com.rplbo.ukdw.todolistfix.agent;

import java.util.List;

/** Rencana tidak dijalankan karena ada aksi yang tidak valid. Tidak ada data yang berubah. */
public final class PlanValidationException extends Exception {
    private final List<String> problems;

    public PlanValidationException(List<String> problems) {
        super("Rencana tidak valid: " + String.join("; ", problems));
        this.problems = List.copyOf(problems);
    }

    /** Satu pesan per aksi yang bermasalah, misalnya "#3 create_task: Proyek 'X' tidak ada...". */
    public List<String> problems() {
        return problems;
    }
}
