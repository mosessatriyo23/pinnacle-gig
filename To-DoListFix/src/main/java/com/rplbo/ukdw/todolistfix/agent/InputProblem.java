package com.rplbo.ukdw.todolistfix.agent;

/**
 * Input tool yang tidak bisa dipakai. Pesannya ditulis untuk agen, jadi boleh menyebut nama argumen dan tool;
 * {@link #userText()} menjelaskan masalah yang sama kepada pengguna di layar Tinjau Rencana.
 */
public final class InputProblem extends IllegalArgumentException {

    private final String userText;

    public InputProblem(String agentText, String userText) {
        super(agentText);
        this.userText = userText;
    }

    public String userText() { return userText; }
}
