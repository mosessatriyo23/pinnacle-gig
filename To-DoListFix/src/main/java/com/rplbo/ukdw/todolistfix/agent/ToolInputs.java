package com.rplbo.ukdw.todolistfix.agent;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/** Validasi dan pembacaan input tool. Pesan error dikirim balik ke Claude supaya ia memperbaiki sendiri. */
public final class ToolInputs {

    private ToolInputs() {}

    /** Memeriksa usulan agen. @return null bila valid, atau masalahnya. */
    public static InputProblem validate(AgentTool tool, Map<String, Object> input) {
        return validate(tool, input, Map.of());
    }

    /** Memeriksa usulan yang sudah ditinjau pengguna, termasuk isian yang hanya boleh diisi pengguna. */
    static InputProblem validateReviewed(AgentTool tool, Map<String, Object> input) {
        return validate(tool, input, tool.userProperties());
    }

    @SuppressWarnings("unchecked")
    private static InputProblem validate(AgentTool tool, Map<String, Object> input, Map<String, Object> userProperties) {
        for (String key : tool.required()) {
            Object v = input.get(key);
            if (v == null || (v instanceof String s && s.isBlank())) {
                return missing("Argumen wajib '" + key + "' tidak diisi.", key);
            }
        }
        for (Map.Entry<String, Object> e : input.entrySet()) {
            Object schema = tool.properties().getOrDefault(e.getKey(), userProperties.get(e.getKey()));
            if (schema == null) {
                return new InputProblem("Argumen '" + e.getKey() + "' tidak dikenal untuk tool " + tool.name() + ".",
                        "Usulan ini berisi data yang tidak dikenal. Hapus centangnya.");
            }
            if (e.getValue() == null) continue;
            String type = String.valueOf(((Map<String, Object>) schema).get("type"));
            Object v = e.getValue();
            boolean ok = switch (type) {
                case "string" -> v instanceof String;
                case "number" -> v instanceof Number;
                case "integer" -> v instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue());
                case "boolean" -> v instanceof Boolean;
                case "array" -> v instanceof List;
                case "object" -> v instanceof Map;
                default -> true;
            };
            if (!ok) return new InputProblem("Argumen '" + e.getKey() + "' harus bertipe " + type + ".",
                    AgentText.field(e.getKey()) + (type.equals("number") || type.equals("integer") ? " harus berupa angka." : " tidak bisa dibaca."));
        }
        return null;
    }

    public static String str(Map<String, Object> in, String key) {
        Object v = in.get(key);
        if (v == null || v.toString().isBlank()) throw missing("'" + key + "' wajib diisi.", key);
        return v.toString().trim();
    }

    public static String optStr(Map<String, Object> in, String key) {
        Object v = in.get(key);
        return v == null || v.toString().isBlank() ? null : v.toString().trim();
    }

    public static Double optNum(Map<String, Object> in, String key) {
        Object v = in.get(key);
        return v instanceof Number n ? n.doubleValue() : null;
    }

    public static double num(Map<String, Object> in, String key) {
        Double d = optNum(in, key);
        if (d == null) throw new InputProblem("'" + key + "' harus berupa angka.", AgentText.field(key) + " harus berupa angka.");
        return d;
    }

    public static int integer(Map<String, Object> in, String key) {
        return (int) Math.round(num(in, key));
    }

    public static Integer optInt(Map<String, Object> in, String key) {
        Double d = optNum(in, key);
        return d == null ? null : (int) Math.round(d);
    }

    @SuppressWarnings("unchecked")
    public static List<Object> list(Map<String, Object> in, String key) {
        Object v = in.get(key);
        return v instanceof List<?> l ? (List<Object>) l : List.of();
    }

    public static LocalDate date(Map<String, Object> in, String key) {
        String s = str(in, key);
        try {
            return LocalDate.parse(s.length() > 10 ? s.substring(0, 10) : s);
        } catch (DateTimeParseException e) {
            throw notADate(key, "YYYY-MM-DD", s);
        }
    }

    /** Deadline: "YYYY-MM-DD" (jam 23:59) atau "YYYY-MM-DDTHH:MM". */
    public static LocalDateTime deadline(Map<String, Object> in, String key) {
        String s = str(in, key);
        try {
            if (s.length() <= 10) return LocalDate.parse(s).atTime(23, 59);
            return LocalDateTime.parse(s);
        } catch (DateTimeParseException e) {
            throw notADate(key, "YYYY-MM-DD atau YYYY-MM-DDTHH:MM", s);
        }
    }

    private static InputProblem missing(String agentText, String key) {
        return new InputProblem(agentText, AgentText.field(key) + " wajib diisi.");
    }

    private static InputProblem notADate(String key, String format, String value) {
        return new InputProblem("'" + key + "' harus berformat " + format + ", bukan '" + value + "'.",
                AgentText.field(key) + " harus berupa tanggal, misalnya 3 Jan 2027.");
    }
}
