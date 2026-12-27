package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.ShellChrome;
import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.dao.KategoriDAOManager;
import com.rplbo.ukdw.todolistfix.dao.KategoriDao;
import com.rplbo.ukdw.todolistfix.dao.TaskDAOManager;
import com.rplbo.ukdw.todolistfix.dao.TaskDao;
import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.model.Task;
import com.rplbo.ukdw.todolistfix.util.DatabaseUtil;
import com.rplbo.ukdw.todolistfix.util.DateText;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;

import com.rplbo.ukdw.todolistfix.dao.TaskDAOManager;
import com.rplbo.ukdw.todolistfix.dao.TaskDao;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.TextAlignment;
import javafx.stage.Stage;
import javafx.event.ActionEvent;
import javafx.application.Platform;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

public class ToDoListController implements Initializable {

    @FXML private Label lblJmMntDtk;
    @FXML private Label lblTglBlnThn;
    @FXML private Hyperlink lblMnthYrCal;
    @FXML private GridPane calenderGrid;
    @FXML private HBox btnHome;
    @FXML private VBox vboxDaftarSemuaTugas;
    @FXML private VBox vboxRingkasanPrioritas;
    @FXML private Label lblSemuaTugas;
    @FXML private Label lblKeteranganTugas;
    @FXML private HBox kepalaDaftar;
    @FXML private Label lblname;
    @FXML private TextField searchbox;
    @FXML private ImageView btnSearch;

    // Tata letak: kartu Proyek dan Prioritas pindah ke bawah bila jendela sempit
    @FXML private Region pageScroll;
    @FXML private VBox kolomSamping, ctrKategori, ctrPrioritas;
    @FXML private HBox barisBawah;
    /** Lebar isi halaman yang cukup untuk tiga kolom tanpa memotong judul tugas. */
    private static final double THREE_COLUMN_WIDTH = 1040;

    // KPI freelancer
    @FXML private Label lblKpiJam, lblKpiJamSub, lblKpiFee, lblKpiFeeSub;
    @FXML private Label lblKpiDeadline, lblKpiDeadlineSub, lblKpiTelat, lblKpiTelatSub;
    @FXML private javafx.scene.control.ProgressBar barKapasitas;

    /** Batas jam kerja per minggu, sama dengan default tool check_capacity agen. */
    static final double WEEKLY_LIMIT_HOURS = 40;
    private static final String NOT_DONE = "(progress IS NULL OR progress != 'Selesai')";

    /** Tugas yang belum selesai, deadline terdekat dulu. */
    private List<Task> tugasAktif = List.of();
    private boolean gagalMemuat;
    private boolean adaProyek;
    /** Tanggal yang diklik di kalender; null berarti daftar menampilkan deadline terdekat. */
    private LocalDate tanggalDipilih;

    private static final String LOAD_FAILED = "Gagal dimuat. Buka ulang halaman ini untuk mencoba lagi.";

    private int currentUserId;
    @FXML private VBox vboxRingkasanKategori;
    private KategoriDao kategoriDao;
    private YearMonth currentYearMonth;
    private final TaskDao taskDao;

    private static final String IMAGE_PATH_PREFIX = "/com/rplbo/ukdw/images/";
    private static final String FXML_PATH_PREFIX = "/com/rplbo/ukdw/todolistfix/";

    public ToDoListController() {
        this.taskDao = new TaskDAOManager();
        this.kategoriDao = new KategoriDAOManager();
    }

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        currentYearMonth = YearMonth.now();
        startClock();
        pageScroll.widthProperty().addListener((o, was, width) -> aturKolom(width.doubleValue() >= THREE_COLUMN_WIDTH));
        aturKolom(false);
        this.currentUserId = SessionHelper.getUserId();

        if (this.currentUserId != -1) {
            String name = getUsernameFromDatabase(this.currentUserId);
            if (lblname != null) lblname.setText(name != null ? name : "User");
            refreshAllSummariesAndCalendar();
        } else {
            if (lblname != null) lblname.setText("Guest");
            tampilkanPesanLogin(vboxDaftarSemuaTugas, "Login untuk lihat tugas.");
            if (vboxRingkasanPrioritas != null) tampilkanPesanLogin(vboxRingkasanPrioritas, "Login untuk lihat prioritas.");
            if (vboxRingkasanKategori != null) tampilkanPesanLogin(vboxRingkasanKategori, "Login untuk lihat proyek.");
            if (lblSemuaTugas != null) lblSemuaTugas.setText("Semua tugas (0)");
        }

    }

    /** Tiga kolom di layar lebar; di layar sempit kartu Proyek dan Prioritas pindah ke baris di bawahnya. */
    private void aturKolom(boolean tigaKolom) {
        if (kolomSamping.isManaged() == tigaKolom) return;
        Pane asal = tigaKolom ? barisBawah : kolomSamping, tujuan = tigaKolom ? kolomSamping : barisBawah;
        asal.getChildren().clear();
        tujuan.getChildren().setAll(ctrKategori, ctrPrioritas);
        for (Pane pane : List.of(asal, tujuan)) {
            pane.setVisible(pane == tujuan);
            pane.setManaged(pane == tujuan);
        }
    }

    public void refreshAllSummariesAndCalendar() {
        if (this.currentUserId == -1) return;
        try {
            tugasAktif = taskDao.getTaskByUser(this.currentUserId);
            gagalMemuat = false;
        } catch (SQLException e) {
            AppLog.error("Gagal memuat daftar tugas", e);
            tugasAktif = List.of();
            gagalMemuat = true;
        }
        loadRingkasanKategori();
        tampilkanDaftarTugas();
        loadFreelancerStats();
        loadRingkasanPrioritas();
        updateCalendar();
    }

    /** Deadline terdekat, atau semua tugas pada tanggal yang dipilih di kalender. */
    private void tampilkanDaftarTugas() {
        List<Task> tampil = tanggalDipilih == null ? tugasAktif.stream().limit(7).toList()
                : tugasAktif.stream().filter(t -> t.getDeadline() != null && t.getDeadline().toLocalDate().equals(tanggalDipilih)).toList();
        lblSemuaTugas.setText(tanggalDipilih == null ? "Semua tugas (" + tugasAktif.size() + ")"
                : DateText.date(tanggalDipilih) + " (" + tampil.size() + ")");
        lblKeteranganTugas.setText(tanggalDipilih == null ? "Deadline terdekat" : "Deadline pada tanggal ini");
        isiDaftar(vboxDaftarSemuaTugas, tampil, true, tanggalDipilih != null ? "Tidak ada deadline pada tanggal ini."
                : "Tidak ada tugas aktif. Klik tombol + di atas untuk menambah tugas.");
        kepalaDaftar.setVisible(!tampil.isEmpty());
        kepalaDaftar.setManaged(!tampil.isEmpty());

        if (tanggalDipilih != null) {
            Hyperlink kembali = new Hyperlink("Kembali ke deadline terdekat");
            kembali.getStyleClass().add("link");
            kembali.setOnAction(e -> pilihTanggal(null));
            vboxDaftarSemuaTugas.getChildren().add(kembali);
        } else if (tugasAktif.isEmpty() && !adaProyek && !gagalMemuat) {
            vboxDaftarSemuaTugas.setAlignment(Pos.TOP_CENTER);
            vboxDaftarSemuaTugas.getChildren().setAll(langkahPertama());
        }
    }

    private void loadRingkasanPrioritas() {
        isiDaftar(vboxRingkasanPrioritas, tugasAktif.stream().filter(Task::isPrioritas).limit(3).toList(), false,
                "Tidak ada tugas prioritas aktif.");
    }

    private void isiDaftar(VBox daftar, List<Task> tugas, boolean bernomor, String pesanKosong) {
        daftar.getChildren().clear();
        daftar.setAlignment(tugas.isEmpty() ? Pos.CENTER : Pos.TOP_LEFT);
        if (tugas.isEmpty()) daftar.getChildren().add(emptyLabel(gagalMemuat ? LOAD_FAILED : pesanKosong));
        int nomor = 1;
        for (Task t : tugas) daftar.getChildren().add(buatBarisTugas(t, bernomor ? nomor++ : 0));
    }

    /** Akun yang masih kosong: dua cara memulai, bukan daftar kosong. */
    private VBox langkahPertama() {
        Label judul = new Label("Mulai dari sini");
        judul.getStyleClass().add("card-title");
        VBox isi = new VBox(8, judul,
                langkah("Tempel brief klien", "btn-primary", "Agen AI menyusun proyek, tugas, dan penawaran dari chat klien.", ShellSupport::agent),
                langkah("Tambah proyek", "btn-ghost", "Atau buat proyeknya sendiri, lalu isi tugas-tugasnya.", this::tambahProyek));
        isi.setAlignment(Pos.CENTER);
        return isi;
    }

    private static VBox langkah(String teks, String gaya, String keterangan, Runnable aksi) {
        Button tombol = new Button(teks);
        tombol.setMnemonicParsing(false);
        tombol.getStyleClass().add(gaya);
        tombol.setOnAction(e -> aksi.run());
        Label ket = new Label(keterangan);
        ket.setWrapText(true);
        ket.setMinHeight(Region.USE_PREF_SIZE);
        ket.setTextAlignment(TextAlignment.CENTER);
        ket.getStyleClass().add("card-caption");
        VBox langkah = new VBox(4, tombol, ket);
        langkah.setAlignment(Pos.CENTER);
        return langkah;
    }

    /** @param tanggal null untuk kembali ke deadline terdekat. */
    private void pilihTanggal(LocalDate tanggal) {
        tanggalDipilih = tanggal;
        Node fokus = calenderGrid.getScene() == null ? null : calenderGrid.getScene().getFocusOwner();
        boolean dariKalender = fokus != null && fokus.getParent() == calenderGrid;
        tampilkanDaftarTugas();
        updateCalendar(); // sel dibuat ulang, jadi fokus keyboard dikembalikan ke tanggal yang sama
        Node sel = calenderGrid.lookup(".selected");
        if (dariKalender && sel != null) sel.requestFocus();
    }

    private void updateCalendar() {
        if (calenderGrid == null || lblMnthYrCal == null || currentYearMonth == null || taskDao == null) {
            return;
        }
        calenderGrid.getChildren().removeIf(node -> GridPane.getRowIndex(node) != null && GridPane.getRowIndex(node) > 0);

        String monthName = currentYearMonth.getMonth().getDisplayName(TextStyle.FULL, Locale.getDefault());
        lblMnthYrCal.setText(monthName + " " + currentYearMonth.getYear());

        LocalDate firstDayOfMonth = currentYearMonth.atDay(1);
        int daysInMonth = currentYearMonth.lengthOfMonth();
        int firstDayColumn = (firstDayOfMonth.getDayOfWeek().getValue()) % 7;

        int column = firstDayColumn;
        int row = 1;
        for (int day = 1; day <= daysInMonth; day++) {
            VBox dayCell = new VBox();
            dayCell.setPrefSize(40, 40);
            dayCell.setAlignment(Pos.CENTER);
            dayCell.setPadding(new Insets(2));
            dayCell.getStyleClass().add("cal-day");

            Label lblTgl = new Label(String.valueOf(day));
            lblTgl.getStyleClass().add("cal-day-num");

            HBox eventBox = new HBox(2);
            eventBox.setAlignment(Pos.CENTER);
            eventBox.setMinHeight(6);

            LocalDate currentDateOfCell = currentYearMonth.atDay(day);
            int jumlahTugas = 0;
            boolean adaTugasPrioritasHariIni = false;

            for (Task task : tugasAktif) {
                if (task.getDeadline() != null && task.getDeadline().toLocalDate().equals(currentDateOfCell)) {
                    jumlahTugas++;
                    if (task.isPrioritas()) {
                        adaTugasPrioritasHariIni = true;
                    }
                }
            }

            if (jumlahTugas > 0) {
                Circle circleBiru = new Circle(2.5, Color.DODGERBLUE);
                eventBox.getChildren().add(circleBiru);
                dayCell.getStyleClass().add("has-task");
            }
            if (adaTugasPrioritasHariIni) {
                Circle circleOranye = new Circle(2.5, Color.web("#F59E0B"));
                eventBox.getChildren().add(circleOranye);
            }
            if (currentDateOfCell.equals(LocalDate.now())) {
                dayCell.getStyleClass().add("today");
            }

            if (currentDateOfCell.equals(tanggalDipilih)) {
                dayCell.getStyleClass().add("selected");
            }

            dayCell.getChildren().addAll(lblTgl, eventBox);
            Runnable pilih = () -> pilihTanggal(currentDateOfCell);
            if (jumlahTugas > 0) {
                ShellChrome.makeClickable(dayCell, DateText.date(currentDateOfCell) + ", " + jumlahTugas + " tugas", pilih);
            } else {
                // Tanggal kosong tidak ikut urutan Tab, supaya tidak perlu melewati 30 sel.
                dayCell.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> pilih.run());
            }
            calenderGrid.add(dayCell, column, row);
            column++;
            if (column == 7) {
                column = 0;
                row++;
            }
        }
    }
  
    /** @param nomor 0 untuk baris tanpa nomor dan bintang, misalnya di kartu Prioritas yang semuanya prioritas. */
    private HBox buatBarisTugas(Task tugas, int nomor) {
        HBox hboxBaris = new HBox(8);
        hboxBaris.setAlignment(Pos.CENTER_LEFT);
        hboxBaris.getStyleClass().add("list-row");
        if (tugas.isPrioritas()) hboxBaris.getStyleClass().add("priority");
        if (nomor > 0) {
            Label lblNo = new Label(nomor + ".");
            lblNo.setMinWidth(20);
            lblNo.getStyleClass().add("list-row-no");
            hboxBaris.getChildren().addAll(lblNo, tandaPrioritas(tugas));
        }

        Label lblJudul = new Label(tugas.getJudul());
        lblJudul.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(lblJudul, Priority.ALWAYS);
        lblJudul.getStyleClass().add("list-row-title");
        hboxBaris.getChildren().add(lblJudul);

        String keterangan = tugas.getJudul();
        if (tugas.getDeadline() != null) {
            LocalDate tanggal = tugas.getDeadline().toLocalDate(), hariIni = LocalDate.now();
            Label lblDeadline = new Label(DateText.near(tanggal, hariIni));
            lblDeadline.setMinWidth(Region.USE_PREF_SIZE);
            lblDeadline.getStyleClass().add("list-row-due");
            if (tanggal.isBefore(hariIni)) lblDeadline.getStyleClass().add("late");
            else if (tanggal.equals(hariIni)) lblDeadline.getStyleClass().add("today");
            hboxBaris.getChildren().add(lblDeadline);
            keterangan += ", deadline " + DateText.deadline(tugas.getDeadline());
        }
        Tooltip.install(hboxBaris, new Tooltip(keterangan));
        ShellChrome.makeClickable(hboxBaris, "Edit tugas " + keterangan, () -> {
            EditTugasController.open(tugas, currentUserId, hboxBaris.getScene().getWindow());
            refreshAllSummariesAndCalendar();
        });
        return hboxBaris;
    }

    private Node tandaPrioritas(Task tugas) {
        Node priorityNode;
        if (tugas.isPrioritas()) {
            ImageView prioritasIcon = new ImageView();
            Image starImage = loadImage("star.png");
            if (starImage != null && !starImage.isError()) {
                prioritasIcon.setImage(starImage);
                prioritasIcon.setFitWidth(10);
                prioritasIcon.setFitHeight(10);
                priorityNode = prioritasIcon;
            } else {
                Label starPlaceholder = new Label("★");
                starPlaceholder.setTextFill(Color.ORANGE);
                starPlaceholder.setStyle("-fx-font-size: 10px;");
                priorityNode = starPlaceholder;
            }
        } else {
            Region placeholder = new Region();
            placeholder.setMinWidth(10);
            placeholder.setPrefWidth(10);
            priorityNode = placeholder;
        }

        return priorityNode;
    }

    @FXML public void onSearchBox(ActionEvent actionEvent) { performSearchAndNavigate(); }
    @FXML public void onSearchImg(MouseEvent mouseEvent) { performSearchAndNavigate(); }

    private void performSearchAndNavigate() {
        String searchQuery = searchbox.getText().trim();
        try {
            ToDoListApplication.navigateToViewAndPassQuery(
                    "semuatugas.fxml", "Hasil Pencarian Tugas", true, searchQuery,
                    com.rplbo.ukdw.todolistfix.controller.SemuaTugasController.class);
        } catch (IOException e) {
            AppLog.error("Gagal membuka hasil pencarian", e);
            DialogUtil.showFailure("Hasil pencarian tidak bisa dibuka");
        }
    }

    private HBox buatBarisKategori(Kategori kategori, int nomor) {
        HBox hboxBaris = new HBox(10);
        hboxBaris.setAlignment(Pos.CENTER_LEFT);
        hboxBaris.getStyleClass().add("list-row");
        Region dot = new Region();
        dot.getStyleClass().addAll("dot", "dot-" + ((nomor - 1) % 6));
        Label lblNama = new Label(kategori.getNamaKategori());
        lblNama.getStyleClass().add("list-row-title");
        lblNama.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(lblNama, Priority.ALWAYS);
        hboxBaris.getChildren().addAll(dot, lblNama);
        return hboxBaris;
    }

    private void loadRingkasanKategori() {
        vboxRingkasanKategori.getChildren().clear();
        try {
            List<Kategori> daftarKategori = kategoriDao.getKategoriByUserId(this.currentUserId);
            adaProyek = !daftarKategori.isEmpty();
            vboxRingkasanKategori.setAlignment(adaProyek ? Pos.TOP_LEFT : Pos.CENTER);
            if (!adaProyek) vboxRingkasanKategori.getChildren().add(emptyLabel("Belum ada proyek."));
            int nomor = 1;
            for (Kategori kategori : daftarKategori) {
                vboxRingkasanKategori.getChildren().add(buatBarisKategori(kategori, nomor++));
            }
        } catch (SQLException e) {
            AppLog.error("Gagal memuat ringkasan proyek", e);
            adaProyek = true; // belum tentu akun kosong
            vboxRingkasanKategori.getChildren().setAll(emptyLabel(LOAD_FAILED));
        }
    }

    private Label emptyLabel(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.getStyleClass().add("empty-state");
        return label;
    }

    /** Isi strip KPI: beban jam minggu ini, nilai proyek aktif, deadline dekat, dan tugas terlambat. */
    private void loadFreelancerStats() {
        if (lblKpiJam == null) return;
        LocalDate today = LocalDate.now();
        LocalDate monday = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY));
        LocalDate sunday = monday.plusDays(6);
        Locale id = Locale.forLanguageTag("id-ID");
        try (Connection conn = DatabaseUtil.getConnection()) {
            // 1. Beban jam minggu ini (task belum selesai dengan deadline Senin-Minggu ini)
            double jam = 0; int tanpaEstimasi = 0, tugasMingguIni = 0;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT estimasi_jam FROM task WHERE idUser = ? AND " + NOT_DONE
                            + " AND substr(deadline,1,10) BETWEEN ? AND ?")) {
                ps.setInt(1, currentUserId);
                ps.setString(2, monday.toString());
                ps.setString(3, sunday.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        tugasMingguIni++;
                        double e = rs.getDouble("estimasi_jam");
                        if (rs.wasNull() || e <= 0) tanpaEstimasi++; else jam += e;
                    }
                }
            }
            double rasio = jam / WEEKLY_LIMIT_HOURS;
            lblKpiJam.setText(String.format(id, "%s / %.0f jam", formatJam(jam, id), WEEKLY_LIMIT_HOURS));
            String sub = tugasMingguIni == 0 ? "Belum ada tugas minggu ini"
                    : rasio > 1 ? "Overload, pertimbangkan geser deadline"
                    : tugasMingguIni + " tugas, sisa " + formatJam(Math.max(0, WEEKLY_LIMIT_HOURS - jam), id) + " jam";
            if (tanpaEstimasi > 0) sub += " · " + tanpaEstimasi + " tanpa estimasi";
            lblKpiJamSub.setText(sub);
            if (barKapasitas != null) {
                barKapasitas.setProgress(Math.min(1.0, rasio));
                barKapasitas.getStyleClass().removeAll("load-high", "load-over");
                if (rasio > 1) barKapasitas.getStyleClass().add("load-over");
                else if (rasio >= 0.8) barKapasitas.getStyleClass().add("load-high");
            }
            setAlert(lblKpiJam, rasio > 1);

            // 2. Nilai proyek aktif (proyek yang masih punya task belum selesai)
            long fee = 0; int proyekAktif = 0, tanpaFee = 0;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT k.fee FROM kategori k WHERE k.user_id = ? AND EXISTS ("
                            + "SELECT 1 FROM task t WHERE t.kategori_id = k.id AND (t.progress IS NULL OR t.progress != 'Selesai'))")) {
                ps.setInt(1, currentUserId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        proyekAktif++;
                        long f = rs.getLong("fee");
                        if (rs.wasNull()) tanpaFee++; else fee += f;
                    }
                }
            }
            lblKpiFee.setText(formatRupiahSingkat(fee, id));
            lblKpiFeeSub.setText(proyekAktif == 0 ? "Belum ada proyek berjalan"
                    : proyekAktif + " proyek berjalan" + (tanpaFee > 0 ? " · " + tanpaFee + " belum ada fee" : ""));

            // 3. Deadline 7 hari ke depan  4. Terlambat
            int dekat = count(conn, "SELECT COUNT(*) FROM task WHERE idUser = ? AND " + NOT_DONE
                    + " AND substr(deadline,1,10) BETWEEN ? AND ?", today.toString(), today.plusDays(7).toString());
            int besok = count(conn, "SELECT COUNT(*) FROM task WHERE idUser = ? AND " + NOT_DONE
                    + " AND substr(deadline,1,10) BETWEEN ? AND ?", today.toString(), today.plusDays(1).toString());
            lblKpiDeadline.setText(dekat + " tugas");
            lblKpiDeadlineSub.setText(dekat == 0 ? "Aman untuk seminggu ke depan"
                    : besok > 0 ? besok + " jatuh tempo hari ini/besok" : "Tidak ada yang jatuh tempo besok");

            int telat = count(conn, "SELECT COUNT(*) FROM task WHERE idUser = ? AND " + NOT_DONE
                    + " AND deadline IS NOT NULL AND deadline != '' AND substr(deadline,1,10) < ?", today.toString());
            lblKpiTelat.setText(telat + " tugas");
            lblKpiTelatSub.setText(telat == 0 ? "Semua tugas masih sesuai jadwal" : "Lewat deadline, kabari klien atau jadwal ulang");
            setAlert(lblKpiTelat, telat > 0);
            lblKpiTelat.getStyleClass().remove("value-ok");
            if (telat == 0) lblKpiTelat.getStyleClass().add("value-ok");
        } catch (SQLException e) {
            AppLog.error("Gagal memuat ringkasan angka", e);
            lblKpiJamSub.setText("Gagal memuat data");
        }
    }

    private int count(Connection conn, String sql, String... dates) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, currentUserId);
            for (int i = 0; i < dates.length; i++) ps.setString(i + 2, dates[i]);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getInt(1) : 0; }
        }
    }

    private static void setAlert(Label label, boolean alert) {
        label.getStyleClass().remove("value-alert");
        if (alert) label.getStyleClass().add("value-alert");
    }

    private static String formatJam(double jam, Locale id) {
        return jam == Math.rint(jam) ? String.format(id, "%.0f", jam) : String.format(id, "%.1f", jam);
    }

    /** 12500000 -> "Rp 12,5 jt", 850000 -> "Rp 850 rb". */
    static String formatRupiahSingkat(long rp, Locale id) {
        if (rp >= 1_000_000_000L) return String.format(id, "Rp %.1f M", rp / 1e9).replace(",0 ", " ");
        if (rp >= 1_000_000L) return String.format(id, "Rp %.1f jt", rp / 1e6).replace(",0 ", " ");
        if (rp >= 1_000L) return String.format(id, "Rp %.0f rb", rp / 1e3);
        return "Rp " + rp;
    }

    private void tampilkanPesanLogin(VBox container, String message) {
        if (container != null) {
            container.getChildren().clear();
            Label lblLogin = emptyLabel(message);
            lblLogin.setPadding(new Insets(10));
            container.getChildren().add(lblLogin);
        }
    }

    private void startClock() {
        ShellSupport.startClock(lblJmMntDtk, lblTglBlnThn);
    }

    private Image loadImage(String imageName) {
        String fullPath = IMAGE_PATH_PREFIX + imageName;
        try (InputStream is = ToDoListController.class.getResourceAsStream(fullPath)) {
            if (is == null) {
                AppLog.warn("Gambar tidak ditemukan: " + fullPath);
                return null;
            }
            return new Image(is);
        } catch (IOException e) {
            AppLog.error("Gagal memuat gambar " + fullPath, e);
            return null;
        }
    }

    private void loadScene(String fxmlFile) {
        String fxmlPath = FXML_PATH_PREFIX + fxmlFile;
        try {
            URL fxmlUrl = getClass().getResource(fxmlPath);
            if (fxmlUrl == null) throw new IOException("File FXML tidak ditemukan: " + fxmlPath);
            Parent root = FXMLLoader.load(fxmlUrl);
            Stage stage = (Stage) btnHome.getScene().getWindow();
            stage.getScene().setRoot(root);
        } catch (IOException e) {
            AppLog.error("Gagal memuat tampilan " + fxmlFile, e);
            DialogUtil.showFailure("Halaman tidak bisa dibuka");
        }
    }

    private String getUsernameFromDatabase(int userId) {
        if (userId == -1) return "Guest";
        String username = "User";
        try (Connection conn = DatabaseUtil.getConnection();
             PreparedStatement stmt = conn.prepareStatement("SELECT username FROM users WHERE id = ?")) {
            stmt.setInt(1, userId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) username = rs.getString("username");
        } catch (SQLException e) {
            AppLog.error("Gagal membaca nama pengguna", e);
        }
        return username;
    }

    @FXML private void handlePrevMnthClick(MouseEvent event) { if(currentYearMonth!=null && calenderGrid != null) currentYearMonth = currentYearMonth.minusMonths(1); updateCalendar(); }
    @FXML private void handleNextMnthClick(MouseEvent event) { if(currentYearMonth!=null && calenderGrid != null) currentYearMonth = currentYearMonth.plusMonths(1); updateCalendar(); }
    @FXML private void handleCalClick(ActionEvent event) { lblMnthYrCal.setVisited(false); if(calenderGrid != null) currentYearMonth = YearMonth.now(); updateCalendar(); }
    @FXML private void handleHomeClick(MouseEvent event) { loadScene("todolist.fxml"); }
    @FXML private void handleExitClick(MouseEvent event) {
        ToDoListApplication.requestExit(); }
    @FXML private void handleSemuaTugasClick(MouseEvent event) {
        try {
            ToDoListApplication.navigateToViewAndPassQuery("semuatugas.fxml", "Semua Tugas", true, "", SemuaTugasController.class);
        } catch (IOException e) { AppLog.error("Gagal membuka Semua Tugas", e); DialogUtil.showFailure("Halaman tidak bisa dibuka"); }
    }
    @FXML private void handleLihatSemua(ActionEvent event) { handleSemuaTugasClick(null); }
    @FXML private void handleKategoriClick(MouseEvent event) { loadScene("kategori.fxml"); }
    @FXML private void handlePrioritasClick(MouseEvent event) { loadScene("prioritas.fxml"); }
    @FXML private void handleLogoutClick(MouseEvent event) {
        SessionHelper.clearUserId(); AgentSession.clear();
        try {
            ToDoListApplication.setRoot("login", "Login", false);
        } catch (IOException e) {
            AppLog.error("Gagal kembali ke halaman login", e);
            DialogUtil.showFailure("Halaman login tidak bisa dibuka");
        }
    }
    @FXML private void handleTambahTugasClick(ActionEvent event) { loadScene("tambahtugas.fxml"); }
    @FXML private void handleTambahKategoriClick(ActionEvent event) { tambahProyek(); }

    private void tambahProyek() {
        // Buka form proyek sebagai dialog (bukan ganti scene), lalu segarkan dashboard.
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(FXML_PATH_PREFIX + "formkategori.fxml"));
            Parent root = loader.load();
            FormKategoriController controller = loader.getController();
            controller.initData(kategoriDao, null, null);
            Stage dialog = new Stage(javafx.stage.StageStyle.UNDECORATED);
            dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
            if (btnHome != null && btnHome.getScene() != null) dialog.initOwner(btnHome.getScene().getWindow());
            dialog.setScene(new Scene(root));
            dialog.showAndWait();
            refreshAllSummariesAndCalendar();
        } catch (IOException e) {
            AppLog.error("Gagal membuka form proyek", e);
            DialogUtil.showFailure("Form proyek tidak bisa dibuka");
        }
    }

    @FXML private void handleAgentClick(MouseEvent event) { ShellSupport.agent(); }
    @FXML private void handleAgentAction(ActionEvent event) { ShellSupport.agent(); }

    @FXML private void handleLogClick(javafx.scene.input.MouseEvent event) { ShellSupport.activity(); }
}
