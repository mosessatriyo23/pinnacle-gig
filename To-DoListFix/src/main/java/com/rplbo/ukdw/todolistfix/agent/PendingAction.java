package com.rplbo.ukdw.todolistfix.agent;

import java.util.LinkedHashMap;
import java.util.Map;

/** Aksi WRITE/EXTERNAL yang diusulkan agen dan menunggu keputusan pengguna. */
public final class PendingAction {

    public enum Status { PROPOSED, APPROVED, REJECTED, EXECUTED, FAILED }

    private final int seq;
    private final AgentTool tool;
    private final Map<String, Object> input;
    private String summary;
    private Status status = Status.PROPOSED;
    private boolean edited;
    private String result;
    private Map<String, Object> undoData = Map.of();

    public PendingAction(int seq, AgentTool tool, Map<String, Object> input, String summary) {
        this.seq = seq;
        this.tool = tool;
        this.input = new LinkedHashMap<>(input);
        this.summary = summary;
    }

    public int seq() { return seq; }
    public AgentTool tool() { return tool; }
    public RiskLevel risk() { return tool.risk(); }
    /** Input bisa diedit dari layar Review Plan sebelum di-approve. */
    public Map<String, Object> input() { return input; }

    /** Mengganti isinya dengan hasil edit pengguna. */
    public void edit(Map<String, Object> newInput) {
        input.clear();
        input.putAll(newInput);
        edited = true;
    }

    public boolean edited() { return edited; }
    public String summary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public Status status() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String result() { return result; }
    public void setResult(String result) { this.result = result; }

    public Map<String, Object> undoData() { return undoData; }
    public void setUndoData(Map<String, Object> undoData) { this.undoData = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(undoData)); }

    public void approve() { status = Status.APPROVED; }
    public void reject() { status = Status.REJECTED; }

    @Override
    public String toString() {
        return "#" + seq + " [" + risk() + "] " + tool.name() + " - " + summary + " (" + status + ")";
    }
}
