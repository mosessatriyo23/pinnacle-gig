package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.PinService;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;

import java.sql.SQLException;

/** Halaman Akun & privasi, dibuka dari kartu nama pengguna di sidebar. */
public class AccountController {

    @FXML private Label lblname;
    @FXML private Label lblJmMntDtk;
    @FXML private Label lblTglBlnThn;
    @FXML private Label lblPin;
    @FXML private Button btnPin;

    public static void open() { ShellSupport.account(); }

    @FXML
    public void initialize() {
        ShellSupport.init(lblname, lblJmMntDtk, lblTglBlnThn);
        showPin();
    }

    private void showPin() {
        boolean exists = true;
        try {
            exists = PinService.hasPin(SessionHelper.getUserId());
        } catch (SQLException e) {
            AppLog.error("Gagal membaca PIN", e);
        }
        lblPin.setText(exists
                ? "PIN 6 digit diminta setiap kali agen akan membuat dokumen untuk klien. Untuk menggantinya, atau bila kamu lupa, siapkan password akunmu."
                : "Kamu belum punya PIN. PIN 6 digit diminta setiap kali agen akan membuat dokumen untuk klien.");
        btnPin.setText(exists ? "Ganti PIN" : "Buat PIN");
    }

    @FXML
    private void handlePin() {
        if (!PinDialog.change(btnPin.getScene().getWindow(), SessionHelper.getUserId(), btnPin.getText())) return;
        showPin();
        DialogUtil.showSuccess("PIN tersimpan", "Pakai PIN baru ini saat menyetujui dokumen untuk klien.");
    }

    @FXML private void handleHomeClick(MouseEvent e) { ShellSupport.home(); }
    @FXML private void handleAgentClick(MouseEvent e) { ShellSupport.agent(); }
    @FXML private void handleLogClick(MouseEvent e) { ShellSupport.activity(); }
    @FXML private void handleSemuaTugasClick(MouseEvent e) { ShellSupport.tasks(); }
    @FXML private void handleKategoriClick(MouseEvent e) { ShellSupport.categories(); }
    @FXML private void handlePrioritasClick(MouseEvent e) { ShellSupport.priorities(); }
    @FXML private void handleLogoutClick(MouseEvent e) { ShellSupport.logout(); }
    @FXML private void handleExitClick(MouseEvent e) { ShellSupport.exit(); }
}
