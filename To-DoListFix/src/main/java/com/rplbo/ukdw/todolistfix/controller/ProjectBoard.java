package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.ClickableVBox;
import com.rplbo.ukdw.todolistfix.Icon;
import com.rplbo.ukdw.todolistfix.ShellChrome;
import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.model.ProjectStatus;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Papan proyek: satu kolom per tahap, satu kartu per proyek. */
final class ProjectBoard {

    private static final String ICON_USER = "M12 4a4 4 0 1 0 0 8a4 4 0 1 0 0-8zM4 21a8 8 0 0 1 16 0";
    private static final String CHOSEN = "chosen";

    private ProjectBoard() {}

    static String rupiah(long amount) {
        return String.format(Locale.forLanguageTag("id-ID"), "Rp %,d", amount);
    }

    /** @param select dipanggil saat kartu diklik atau ditekan Enter; @param open bila kartunya sudah dipilih, jadi klik dua kali membukanya */
    static void show(Pane board, List<Kategori> projects, Consumer<Kategori> select, Consumer<Kategori> open) {
        board.getChildren().clear();
        for (ProjectStatus status : ProjectStatus.values()) {
            List<Kategori> inColumn = projects.stream().filter(k -> k.getStatus() == status).toList();
            board.getChildren().add(column(status, inColumn, select, open));
        }
    }

    /** Menandai kartu proyek yang sedang dipilih; null untuk tidak ada. */
    static void select(Pane board, Kategori project) {
        for (Node node : board.lookupAll(".board-card")) {
            node.getStyleClass().remove(CHOSEN);
            boolean chosen = project != null && node.getUserData() == project;
            if (chosen) node.getStyleClass().add(CHOSEN);
            node.setAccessibleText(name((Kategori) node.getUserData()) + (chosen ? ", dipilih" : ""));
        }
    }

    private static String name(Kategori project) { return "Proyek " + project.getNamaKategori(); }

    private static Node column(ProjectStatus status, List<Kategori> projects, Consumer<Kategori> select, Consumer<Kategori> open) {
        Label title = new Label(status.label());
        title.getStyleClass().add("card-title");
        Label count = new Label(String.valueOf(projects.size()));
        count.getStyleClass().add("board-count");
        HBox head = new HBox(8, title, count);
        head.setAlignment(Pos.CENTER_LEFT);

        VBox cards = new VBox(10);
        for (Kategori project : projects) cards.getChildren().add(card(project, select, open));
        if (projects.isEmpty()) {
            Label empty = new Label("Belum ada proyek di tahap ini.");
            empty.setWrapText(true);
            empty.getStyleClass().add("empty-state");
            cards.getChildren().add(empty);
        }
        ScrollPane scroll = new ScrollPane(cards);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("board-scroll");
        scroll.setMinHeight(0);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox column = new VBox(head, scroll);
        column.getStyleClass().add("board-column");
        column.setPrefWidth(100); // ketiganya sama lebar, berapa pun isinya
        HBox.setHgrow(column, Priority.ALWAYS);
        return column;
    }

    private static Node card(Kategori project, Consumer<Kategori> select, Consumer<Kategori> open) {
        Label title = new Label(project.getNamaKategori());
        title.setWrapText(true);
        title.setMinHeight(Region.USE_PREF_SIZE);
        title.getStyleClass().add("board-title");
        ClickableVBox card = new ClickableVBox();
        card.getStyleClass().add("board-card");
        card.setUserData(project);
        card.getChildren().add(title);

        String client = project.getClientName();
        if (client != null && !client.isBlank()) card.getChildren().add(meta(ICON_USER, client));

        HBox foot = new HBox(8);
        foot.setAlignment(Pos.CENTER_LEFT);
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        Label fee = new Label(project.getFee() == null ? "Fee belum diisi" : rupiah(project.getFee()));
        fee.getStyleClass().add("board-meta");
        foot.getChildren().addAll(fee, gap);
        if (project.getJumlahTugas() > 0) {
            foot.getChildren().add(meta(AgentUi.ICON_CHECK, project.getJumlahTugasSelesai() + "/" + project.getJumlahTugas() + " tugas"));
        }
        card.getChildren().add(foot);

        ShellChrome.makeClickable(card, name(project),
                () -> (card.getStyleClass().contains(CHOSEN) ? open : select).accept(project));
        return card;
    }

    private static Label meta(String icon, String text) {
        Label label = new Label(text, new Icon(icon, 14, "btn-glyph"));
        label.getStyleClass().add("board-meta");
        return label;
    }
}
