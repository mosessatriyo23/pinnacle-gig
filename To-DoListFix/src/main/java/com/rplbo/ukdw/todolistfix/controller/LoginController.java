package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.dao.UserDAOManager;
import com.rplbo.ukdw.todolistfix.model.User;
import com.rplbo.ukdw.todolistfix.util.Accounts;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.DemoData;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;

import java.sql.SQLException;

public class LoginController {

    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private CheckBox rememberCheck;
    @FXML private Button loginButton;
    @FXML private Hyperlink registerLink;
    @FXML private Label errorLabel;
    @FXML private Label lblDemo;

    @FXML
    public void initialize() {
        lblDemo.setText("Coba dulu dengan akun demo:  " + DemoData.USERNAME + "  /  " + DemoData.PASSWORD);
        // Data dari versi lama, atau yang akun demonya sudah dihapus, tidak punya akun ini.
        try {
            lblDemo.setVisible(!new UserDAOManager().findByName(DemoData.USERNAME).isEmpty());
        } catch (SQLException e) {
            AppLog.error("Gagal mencari akun demo", e);
        }
    }

    @FXML
    private void navigateToRegister() {
        ShellSupport.register();
    }

    /** Dipanggil halaman daftar setelah akun dibuat. */
    void showRegistered(String username) {
        usernameField.setText(username);
        showMessage("Akun \"" + username + "\" sudah dibuat. Masuk dengan password barumu.", true);
        Platform.runLater(passwordField::requestFocus);
    }

    @FXML
    private void handleLogin() {
        String username = usernameField.getText();
        String password = passwordField.getText();
        if (username.isBlank() || password.isEmpty()) {
            showMessage("Isi username dan password dulu.", false);
            return;
        }
        boolean remember = rememberCheck.isSelected();

        // Pemeriksaan bcrypt sengaja lambat, jadi jangan di thread layar.
        Task<Accounts.Check> check = new Task<>() {
            @Override
            protected Accounts.Check call() throws SQLException {
                return Accounts.signIn(username, password);
            }
        };
        check.setOnSucceeded(e -> {
            setBusy(false);
            User user = check.getValue().user();
            if (user == null) {
                showMessage(check.getValue().problem("Username atau password salah."), false);
                return;
            }
            SessionHelper.login(user.getId(), remember);
            ShellSupport.home();
        });
        check.setOnFailed(e -> {
            setBusy(false);
            AppLog.error("Gagal memeriksa login", check.getException());
            showMessage("Belum bisa masuk karena data akun gagal dibaca. Coba lagi.", false);
        });
        setBusy(true);
        Thread worker = new Thread(check, "pinnacle-login");
        worker.setDaemon(true);
        worker.start();
    }

    private void setBusy(boolean busy) {
        loginButton.setDisable(busy);
        registerLink.setDisable(busy);
        loginButton.setText(busy ? "Memeriksa…" : "Masuk");
        if (busy) errorLabel.setText("");
    }

    private void showMessage(String text, boolean success) {
        errorLabel.getStyleClass().removeAll("auth-error", "auth-success");
        errorLabel.getStyleClass().add(success ? "auth-success" : "auth-error");
        errorLabel.setText(text);
    }

    public void onCloseLogin(MouseEvent mouseEvent) {
        ToDoListApplication.requestExit();
    }
}
