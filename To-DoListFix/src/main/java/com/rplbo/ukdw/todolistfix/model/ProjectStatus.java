package com.rplbo.ukdw.todolistfix.model;

/** Tahap sebuah proyek. Di database BERJALAN disimpan sebagai NULL, sama seperti proyek dari versi lama. */
public enum ProjectStatus {
    BERJALAN("Berjalan"), SELESAI("Selesai"), LUNAS("Lunas");

    private final String label;

    ProjectStatus(String label) { this.label = label; }

    public String label() { return label; }

    /** Berjalan dan Selesai bisa bolak-balik. Lunas hanya dari Selesai, dan setelah itu terkunci. */
    public boolean canBecome(ProjectStatus next) {
        return switch (this) {
            case BERJALAN -> next == SELESAI;
            case SELESAI -> next != SELESAI;
            case LUNAS -> false;
        };
    }

    public String stored() { return this == BERJALAN ? null : label; }

    public static ProjectStatus of(String stored) {
        for (ProjectStatus s : values()) if (s.label.equals(stored)) return s;
        return BERJALAN;
    }
}
