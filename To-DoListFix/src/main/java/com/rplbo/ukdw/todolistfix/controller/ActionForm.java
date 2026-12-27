package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.AgentTool;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Form edit satu usulan agen. Dibuat dari skema input tool, jadi semua tool bisa diedit. */
final class ActionForm extends VBox {

    private static final Set<String> LONG_TEXT = Set.of("description", "body", "notes", "reason");
    private static final Map<String, String> FIELD_LABELS = Map.ofEntries(
            Map.entry("title", "Judul task"), Map.entry("deadline", "Deadline (YYYY-MM-DD)"),
            Map.entry("estimated_hours", "Estimasi jam"), Map.entry("project_name", "Proyek"),
            Map.entry("description", "Deskripsi"), Map.entry("priority", "Prioritas"),
            Map.entry("name", "Nama proyek"), Map.entry("client_name", "Nama klien"),
            Map.entry("fee", "Fee (Rp)"), Map.entry("revision_quota", "Kuota revisi"),
            Map.entry("scope", "Scope (satu per baris)"), Map.entry("task_id", "ID task"),
            Map.entry("new_deadline", "Deadline baru (YYYY-MM-DD)"), Map.entry("reason", "Alasan"),
            Map.entry("valid_until", "Berlaku sampai (YYYY-MM-DD)"), Map.entry("notes", "Catatan"),
            Map.entry("to_name", "Penerima"), Map.entry("subject", "Subjek"),
            Map.entry("body", "Isi email"), Map.entry("items", "Rincian harga"));

    private final AgentTool tool;
    private final Map<String, Object> original;
    private final Map<String, Node> controls = new LinkedHashMap<>();

    ActionForm(AgentTool tool, Map<String, Object> input) {
        super(10);
        this.tool = tool;
        this.original = input;
        setPadding(new Insets(6, 20, 6, 20));
        setPrefWidth(460);

        // Field wajib dulu (urutan skema), lalu field opsional.
        List<String> keys = new ArrayList<>(tool.required());
        tool.properties().keySet().stream().filter(k -> !keys.contains(k)).sorted().forEach(keys::add);
        for (String key : keys) {
            if (tool.properties().get(key) == null) continue;
            Label label = new Label(label(key) + (tool.required().contains(key) ? " *" : ""));
            label.getStyleClass().add("field-label");
            Node control = control(key, input.get(key));
            label.setLabelFor(control);
            controls.put(key, control);
            getChildren().add(new VBox(4, label, control));
        }
    }

    /** Perkiraan tinggi isi, untuk ukuran dialog. */
    double estimatedHeight() {
        double items = controls.values().stream().filter(QuotationItemsEditor.class::isInstance)
                .mapToInt(n -> ((QuotationItemsEditor) n).size()).sum();
        return 70 * controls.size() + 46 * items;
    }

    Node control(String key) { return controls.get(key); }

    private Node control(String key, Object value) {
        String type = type(key);
        if ("boolean".equals(type)) {
            CheckBox cb = new CheckBox(String.valueOf(schema(key).getOrDefault("description", "")));
            cb.setSelected(Boolean.TRUE.equals(value));
            return cb;
        }
        List<?> list = value instanceof List<?> l ? l : List.of();
        if ("array".equals(type) && !isStringArray(key)) return new QuotationItemsEditor(list);
        if ("array".equals(type) || LONG_TEXT.contains(key)) {
            TextArea area = new TextArea("array".equals(type)
                    ? String.join("\n", list.stream().map(String::valueOf).toList()) : display(value));
            area.setWrapText(true);
            area.setPrefRowCount("array".equals(type) ? 3 : 4);
            if ("array".equals(type)) area.setPromptText("Satu item per baris");
            return area;
        }
        TextField field = new TextField(display(value));
        field.setPromptText(String.valueOf(schema(key).getOrDefault("description", "")));
        return field;
    }

    /**
     * @param errors diisi satu pesan per isian yang salah; hasilnya jangan dipakai bila tidak kosong.
     * @return input baru untuk tool.
     */
    Map<String, Object> read(List<String> errors) {
        Map<String, Object> result = new LinkedHashMap<>(original);
        controls.forEach((key, control) -> {
            if (control instanceof CheckBox cb) {
                result.put(key, cb.isSelected());
            } else if (control instanceof QuotationItemsEditor items) {
                result.put(key, items.read(errors));
            } else if (control instanceof TextInputControl input) {
                String text = input.getText() == null ? "" : input.getText().trim();
                if (text.isEmpty()) {
                    result.remove(key);
                    return;
                }
                try {
                    result.put(key, switch (type(key)) {
                        case "integer" -> (Object) Long.parseLong(text.replace(".", "").replace(",", ""));
                        case "number" -> (Object) ReviewPlanController.parseNumber(text);
                        case "array" -> text.lines().map(String::trim).filter(s -> !s.isEmpty()).toList();
                        default -> text;
                    });
                } catch (NumberFormatException e) {
                    errors.add(label(key) + " harus berupa angka.");
                }
            }
        });
        return result;
    }

    private boolean isStringArray(String key) {
        return schema(key).get("items") instanceof Map<?, ?> items && "string".equals(items.get("type"));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> schema(String key) {
        return (Map<String, Object>) tool.properties().get(key);
    }

    private String type(String key) { return String.valueOf(schema(key).get("type")); }

    private static String label(String key) { return FIELD_LABELS.getOrDefault(key, key); }

    private static String display(Object value) {
        if (value == null) return "";
        if (value instanceof Double d && d == Math.rint(d)) return String.valueOf(d.longValue());
        return String.valueOf(value);
    }
}
