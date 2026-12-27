package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.agent.tools.PinnacleTools;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;

/** Baris rincian harga penawaran yang bisa diedit, ditambah, dan dihapus. Totalnya ikut berubah. */
final class QuotationItemsEditor extends VBox {

    private record Row(TextField description, TextField amount) {}

    private final List<Row> rows = new ArrayList<>();
    private final VBox rowBox = new VBox(6);
    private final Label total = new Label();

    QuotationItemsEditor(List<?> items) {
        super(8);
        for (Object item : items) {
            if (item instanceof Map<?, ?> m) addRow(text(m.get("description")), format(m.get("amount")));
        }
        Button add = new Button("Tambah item");
        add.getStyleClass().addAll("btn-ghost", "btn-sm");
        add.setMnemonicParsing(false);
        add.setOnAction(e -> addRow("", "").description().requestFocus());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        total.getStyleClass().add("doc-total");
        HBox footer = new HBox(8, add, spacer, total);
        footer.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(rowBox, footer);
        refreshTotal();
    }

    int size() { return rows.size(); }

    private Row addRow(String description, String amount) {
        TextField desc = new TextField(description);
        desc.setPromptText("Pekerjaan");
        HBox.setHgrow(desc, Priority.ALWAYS);
        TextField value = new TextField(amount);
        value.setPromptText("Nominal (Rp)");
        value.setAlignment(Pos.CENTER_RIGHT);
        value.setPrefWidth(130);
        value.setMinWidth(130);
        value.textProperty().addListener((o, a, b) -> refreshTotal());

        SVGPath glyph = new SVGPath();
        glyph.setContent(AgentUi.ICON_X);
        glyph.getStyleClass().add("btn-glyph");
        glyph.setScaleX(0.6);
        glyph.setScaleY(0.6);
        Button remove = new Button();
        remove.setGraphic(glyph);
        remove.getStyleClass().addAll("btn-icon", "btn-icon-danger");
        remove.setTooltip(new Tooltip("Hapus item"));
        remove.setAccessibleText("Hapus item");

        Row row = new Row(desc, value);
        HBox line = new HBox(8, desc, value, remove);
        line.setAlignment(Pos.CENTER_LEFT);
        remove.setOnAction(e -> {
            rows.remove(row);
            rowBox.getChildren().remove(line);
            renumber();
            refreshTotal();
        });
        rows.add(row);
        rowBox.getChildren().add(line);
        renumber();
        return row;
    }

    private void renumber() {
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).description().setAccessibleText("Pekerjaan item " + (i + 1));
            rows.get(i).amount().setAccessibleText("Nominal item " + (i + 1) + " dalam rupiah");
        }
    }

    private void refreshTotal() {
        double sum = rows.stream().map(r -> parseAmount(r.amount().getText()))
                .filter(OptionalDouble::isPresent).mapToDouble(OptionalDouble::getAsDouble).sum();
        total.setText("Total " + PinnacleTools.rupiah(sum));
    }

    /** @param errors diisi satu pesan per isian yang salah. Baris yang kosong diabaikan. */
    List<Map<String, Object>> read(List<String> errors) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            String description = text(rows.get(i).description().getText()).trim();
            String amountText = text(rows.get(i).amount().getText()).trim();
            if (description.isEmpty() && amountText.isEmpty()) continue;
            OptionalDouble amount = parseAmount(amountText);
            if (description.isEmpty()) errors.add("Item " + (i + 1) + ": isi nama pekerjaannya.");
            if (amount.isEmpty()) errors.add("Item " + (i + 1) + ": nominal harus angka lebih dari 0, misalnya 1.500.000.");
            if (description.isEmpty() || amount.isEmpty()) continue;
            double v = amount.getAsDouble();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("description", description);
            item.put("amount", v == Math.rint(v) ? (Object) (long) v : (Object) v);
            items.add(item);
        }
        if (items.isEmpty() && errors.isEmpty()) errors.add("Rincian harga butuh minimal satu item.");
        return items;
    }

    /** "Rp1.500.000" atau "1500000" menjadi 1500000; kosong bila bukan angka lebih dari 0. */
    static OptionalDouble parseAmount(String text) {
        try {
            double v = ReviewPlanController.parseNumber(text(text).trim().replaceFirst("(?i)^rp\\.?\\s*", ""));
            return v > 0 && !Double.isInfinite(v) ? OptionalDouble.of(v) : OptionalDouble.empty();
        } catch (NumberFormatException e) {
            return OptionalDouble.empty();
        }
    }

    private static String format(Object amount) {
        if (!(amount instanceof Number n)) return text(amount);
        return NumberFormat.getNumberInstance(new Locale("id", "ID")).format(n.doubleValue());
    }

    private static String text(Object value) {
        return value == null ? "" : value.toString();
    }
}
