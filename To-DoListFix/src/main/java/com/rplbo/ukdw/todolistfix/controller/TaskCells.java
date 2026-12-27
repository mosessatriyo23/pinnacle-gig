package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.model.Task;
import com.rplbo.ukdw.todolistfix.util.DateText;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.function.Function;

/** Isi sel yang sama di tabel Semua Tugas dan Prioritas. */
final class TaskCells {

    private TaskCells() {}

    /** Teks satu baris; versi lengkapnya ada di tooltip karena kolomnya bisa terlalu sempit. */
    static void text(TableColumn<Task, String> column, Function<Task, String> value, Function<Task, String> tooltip) {
        column.setCellValueFactory(cd -> new ReadOnlyObjectWrapper<>(value.apply(cd.getValue())));
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                Task task = empty || getTableRow() == null ? null : getTableRow().getItem();
                setText(empty ? null : item);
                String full = task == null ? null : tooltip.apply(task);
                setTooltip(full == null || full.isBlank() ? null : new Tooltip(full));
            }
        });
    }

    static String title(Task task) { return task.getJudul(); }

    static String description(Task task) { return task.getDeskripsi() == null ? "" : task.getDeskripsi(); }

    static String titleAndDescription(Task task) {
        return description(task).isBlank() ? title(task) : title(task) + "\n" + description(task);
    }

    static String project(Task task) { return task.getNamaKategori() == null ? "Tanpa proyek" : task.getNamaKategori(); }

    /** Tanggal, dengan "Terlambat" atau "Hari ini" di bawahnya untuk tugas yang belum selesai. */
    static void deadline(TableColumn<Task, LocalDateTime> column) {
        column.setCellValueFactory(cd -> new ReadOnlyObjectWrapper<>(cd.getValue().getDeadline()));
        column.setCellFactory(col -> new TableCell<>() {
            private final Label date = new Label();
            private final Label mark = new Label();
            private final VBox box = new VBox(date, mark);
            {
                box.getStyleClass().add("deadline-cell");
                mark.getStyleClass().add("list-row-due");
            }

            @Override
            protected void updateItem(LocalDateTime item, boolean empty) {
                super.updateItem(item, empty);
                Task task = empty || getTableRow() == null ? null : getTableRow().getItem();
                setGraphic(empty ? null : box);
                if (empty) return;
                date.setText(item == null ? "-" : DateText.deadline(item));
                LocalDate today = LocalDate.now(), day = item == null ? null : item.toLocalDate();
                boolean open = day != null && task != null && !"Selesai".equals(task.getProgress());
                boolean late = open && day.isBefore(today), now = open && day.equals(today);
                mark.setText(late || now ? DateText.near(day, today) : "");
                mark.getStyleClass().removeAll("late", "today");
                if (late || now) mark.getStyleClass().add(late ? "late" : "today");
                mark.setManaged(late || now);
                mark.setVisible(late || now);
            }
        });
    }
}
