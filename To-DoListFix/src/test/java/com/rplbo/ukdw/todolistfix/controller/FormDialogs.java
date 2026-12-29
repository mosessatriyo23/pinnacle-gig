package com.rplbo.ukdw.todolistfix.controller;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.stage.Window;

import static com.rplbo.ukdw.todolistfix.FxTestSupport.fx;
import static com.rplbo.ukdw.todolistfix.FxTestSupport.waitFor;

/** Mengisi {@link FormDialog} yang sedang tampil, seperti yang dilakukan pengguna. */
final class FormDialogs {

    private FormDialogs() {}

    /** Dialog yang sedang tampil dengan judul ini. */
    static DialogPane dialog(String title) throws Exception {
        waitFor("dialog " + title, () -> find(title) != null);
        return fx(() -> find(title));
    }

    static DialogPane find(String title) {
        return Window.getWindows().stream().filter(w -> w.isShowing() && w instanceof Stage s && title.equals(s.getTitle()))
                .map(w -> w.getScene().getRoot()).filter(DialogPane.class::isInstance).map(DialogPane.class::cast).findFirst().orElse(null);
    }

    /** Mengisi kolom, menekan tombol utama, lalu mengembalikan pesan di dialog. */
    static String submit(DialogPane dialog, String... fields) throws Exception {
        return fx(() -> {
            for (int i = 0; i < fields.length; i += 2) ((TextField) dialog.lookup("#" + fields[i])).setText(fields[i + 1]);
            button(dialog, ButtonBar.ButtonData.OK_DONE).fire();
            return message(dialog);
        });
    }

    static Button button(DialogPane dialog, ButtonBar.ButtonData kind) {
        return (Button) dialog.lookupButton(dialog.getButtonTypes().stream().filter(b -> b.getButtonData() == kind).findFirst().orElseThrow());
    }

    static String message(DialogPane dialog) { return ((Label) dialog.lookup("#formMessage")).getText(); }

    /** Semua node jenis ini, juga yang ada di dalam ScrollPane yang belum tampil. */
    static <T extends Node> List<T> all(Node root, Class<T> type) {
        List<T> found = new ArrayList<>();
        if (type.isInstance(root)) found.add(type.cast(root));
        if (root instanceof ScrollPane scroll) found.addAll(all(scroll.getContent(), type));
        else if (root instanceof Parent p) p.getChildrenUnmodifiable().forEach(n -> found.addAll(all(n, type)));
        return found;
    }
}
