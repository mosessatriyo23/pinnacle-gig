package com.rplbo.ukdw.todolistfix.controller;

import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.List;

/** Pesan dari DialogUtil yang sedang tampil. */
final class Messages {

    private Messages() {}

    private static List<Parent> panes() {
        return Window.getWindows().stream().filter(w -> w instanceof Stage s && s.getModality() == Modality.APPLICATION_MODAL && s.isShowing())
                .map(w -> w.getScene().getRoot()).toList();
    }

    static String visible() {
        StringBuilder text = new StringBuilder();
        for (Parent p : panes()) FormDialogs.all(p, Label.class).forEach(l -> text.append(l.getText()).append('\n'));
        return text.toString();
    }

    static void closeAlerts() { panes().forEach(p -> p.getScene().getWindow().hide()); }

    static void confirm(String action) {
        panes().stream().flatMap(p -> FormDialogs.all(p, Button.class).stream()).filter(b -> action.equals(b.getText())).findFirst().orElseThrow().fire();
    }
}
