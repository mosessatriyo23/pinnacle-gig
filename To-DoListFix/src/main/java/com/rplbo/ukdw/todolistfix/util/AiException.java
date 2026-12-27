package com.rplbo.ukdw.todolistfix.util;

/** AI tidak menghasilkan jawaban yang bisa dipakai. Pesannya aman dan singkat untuk ditampilkan ke pengguna. */
public class AiException extends RuntimeException {
    public AiException(String message, Throwable cause) {
        super(message, cause);
    }
}
