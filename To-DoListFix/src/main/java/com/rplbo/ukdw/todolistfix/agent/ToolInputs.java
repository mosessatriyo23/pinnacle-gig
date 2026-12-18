package com.rplbo.ukdw.todolistfix.agent;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/** Validasi dan pembacaan input tool. Pesan error dikirim balik ke Claude supaya ia memperbaiki sendiri. */
public final class ToolInputs {

    private ToolInputs() {}

    /** @return null bila valid, atau pesan kesalahan. */
    @SuppressWarnings("unchecked")
    public static String validate(AgentTool tool, Map<String, Object> input) {
        for (String key : tool.required()) {
            Object v = input.get(key);
            if (v == null || (v instanceof String s && s.isBlank())) {
                return "Argumen wajib '" + key + "' tidak diisi.";
            }
        }
        for (Map.Entry<String, Object> e : input.entrySet()) {
            Object schema = tool.properties().get(e.getKey());
            if (schema == null) {
                return "Argumen '" + e.getKey() + "' tidak dikenal untuk tool " + tool.name() + ".";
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
            if (!ok) return "Argumen '" + e.getKey() + "' harus bertipe " + type + ".";
        }
        return null;
    }

    public static String str(Map<String, Object> in, String key) {
        Object v = in.get(key);
        if (v == null || v.toString().isBlank()) throw new IllegalArgumentException("'" + key + "' wajib diisi.");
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
        if (d == null) throw new IllegalArgumentException("'" + key + "' harus berupa angka.");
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
            throw new IllegalArgumentException("'" + key + "' harus berformat YYYY-MM-DD, bukan '" + s + "'.");
        }
    }

    /** Deadline: "YYYY-MM-DD" (jam 23:59) atau "YYYY-MM-DDTHH:MM". */
    public static LocalDateTime deadline(Map<String, Object> in, String key) {
        String s = str(in, key);
        try {
            if (s.length() <= 10) return LocalDate.parse(s).atTime(23, 59);
            return LocalDateTime.parse(s);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("'" + key + "' harus berformat YYYY-MM-DD atau YYYY-MM-DDTHH:MM, bukan '" + s + "'.");
        }
    }
}
