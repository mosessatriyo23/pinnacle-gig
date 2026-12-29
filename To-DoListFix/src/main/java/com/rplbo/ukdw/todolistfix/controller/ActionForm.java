package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.AgentText;
import com.rplbo.ukdw.todolistfix.agent.AgentTool;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.VBox;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Form edit satu usulan agen. Dibuat dari skema input tool, jadi semua tool bisa diedit. */
final class ActionForm extends VBox {

    private static final Set<String> LONG_TEXT = Set.of("description", "body", "notes", "reason", "payment_terms");
    private static final int DATE_LENGTH = "YYYY-MM-DD".length();
    private static final Set<String> DATES = Set.of("deadline", "new_deadline", "valid_until");
    /** Nomor tugas di database tidak berarti bagi pengguna, jadi tidak ditampilkan dan tetap seperti aslinya. */
    private static final Set<String> HIDDEN = Set.of("task_id");

    private final AgentTool tool;
    /** Isian yang diusulkan agen dan yang hanya boleh diisi pengguna. */
    private final Map<String, Object> schemas = new LinkedHashMap<>();
    private final Map<String, Object> original;
    private final Map<String, Node> controls = new LinkedHashMap<>();

    ActionForm(AgentTool tool, Map<String, Object> input) {
        super(10);
        this.tool = tool;
        this.original = input;
        setPadding(new Insets(6, 20, 6, 20));
        setPrefWidth(460);

        schemas.putAll(tool.userProperties());
        schemas.putAll(tool.properties());
        // Yang harus diisi pengguna dulu, lalu field wajib (urutan skema), lalu field opsional.
        List<String> keys = new ArrayList<>(tool.userProperties().keySet());
        keys.addAll(tool.required());
        tool.properties().keySet().stream().filter(k -> !keys.contains(k)).sorted().forEach(keys::add);
        for (String key : keys) {
            if (schemas.get(key) == null || HIDDEN.contains(key)) continue;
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
        return 70 * controls.size() + 46 * items + (controls.containsKey("body") ? 100 : 0);
    }

    Node control(String key) { return controls.get(key); }

    private Node control(String key, Object value) {
        String type = type(key);
        if ("boolean".equals(type)) {
            CheckBox cb = new CheckBox(String.valueOf(schema(key).getOrDefault("description", "")));
            cb.setSelected(Boolean.TRUE.equals(value));
            return cb;
        }
        if (DATES.contains(key)) {
            DatePicker picker = new DatePicker(value == null ? null : LocalDate.parse(value.toString().substring(0, DATE_LENGTH)));
            picker.setMaxWidth(Double.MAX_VALUE);
            picker.setPromptText("Pilih tanggal");
            DateInput.prepare(picker);
            // JavaFX baru mengisi teksnya saat ditampilkan, padahal readDate() membaca teks ini.
            picker.getEditor().setText(picker.getConverter().toString(picker.getValue()));
            return picker;
        }
        List<?> list = value instanceof List<?> l ? l : List.of();
        if ("array".equals(type) && !isStringArray(key)) return new QuotationItemsEditor(list);
        if ("array".equals(type) || LONG_TEXT.contains(key)) {
            TextArea area = new TextArea("array".equals(type)
                    ? String.join("\n", list.stream().map(String::valueOf).toList()) : display(value));
            area.setWrapText(true);
            area.setPrefRowCount("array".equals(type) ? 3 : "body".equals(key) ? 9 : 4);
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
            } else if (control instanceof DatePicker picker) {
                readDate(key, picker, result, errors);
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

    /** Tanggal kembali menjadi YYYY-MM-DD untuk tool; jam yang diusulkan agen dipertahankan. */
    private void readDate(String key, DatePicker picker, Map<String, Object> result, List<String> errors) {
        LocalDate date;
        try {
            // Dibaca dari teksnya, karena ketikan yang belum di-Enter belum masuk ke getValue().
            date = picker.getConverter().fromString(picker.getEditor().getText());
        } catch (DateTimeException e) {
            errors.add(label(key) + " harus berupa tanggal, misalnya 3 Jan 2027.");
            return;
        }
        if (date == null) {
            result.remove(key);
            return;
        }
        String before = original.get(key) == null ? "" : original.get(key).toString();
        result.put(key, date + (before.length() > DATE_LENGTH ? before.substring(DATE_LENGTH) : ""));
    }

    private boolean isStringArray(String key) {
        return schema(key).get("items") instanceof Map<?, ?> items && "string".equals(items.get("type"));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> schema(String key) {
        return (Map<String, Object>) schemas.get(key);
    }

    private String type(String key) { return String.valueOf(schema(key).get("type")); }

    private static String label(String key) { return AgentText.field(key); }

    private static String display(Object value) {
        if (value == null) return "";
        if (value instanceof Double d && d == Math.rint(d)) return String.valueOf(d.longValue());
        return String.valueOf(value);
    }
}
