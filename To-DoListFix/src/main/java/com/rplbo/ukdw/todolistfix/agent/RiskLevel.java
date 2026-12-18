package com.rplbo.ukdw.todolistfix.agent;

/**
 * Tingkat risiko sebuah tool.
 * READ     : boleh langsung dijalankan agen (tidak mengubah apa pun).
 * WRITE    : mengubah database, wajib di-approve pengguna.
 * EXTERNAL : keluar aplikasi / menyangkut uang, wajib approve + PIN.
 */
public enum RiskLevel {
    READ, WRITE, EXTERNAL;

    public boolean needsApproval() {
        return this != READ;
    }

    public boolean needsPin() {
        return this == EXTERNAL;
    }
}
