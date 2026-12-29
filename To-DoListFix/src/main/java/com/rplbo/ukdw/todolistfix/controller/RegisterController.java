package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.dao.UserDAO;
import com.rplbo.ukdw.todolistfix.dao.UserDAOManager;
import com.rplbo.ukdw.todolistfix.model.User;
import com.rplbo.ukdw.todolistfix.util.Accounts;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import org.mindrot.jbcrypt.BCrypt;

import java.sql.SQLException;

public class RegisterController {

    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private PasswordField confirmPasswordField;
    @FXML private Button registerButton;
    @FXML private Hyperlink loginLink;
    @FXML private Label errorLabel;

    private final UserDAO userDao = new UserDAOManager();

    @FXML
    private void handleRegister() {
        String username = usernameField.getText().trim();
        String password = passwordField.getText();
        String confirmPassword = confirmPasswordField.getText();
        if (username.isEmpty() || password.isEmpty() || confirmPassword.isEmpty()) {
            errorLabel.setText("Isi semua kolom dulu.");
            return;
        }
        if (!password.equals(confirmPassword)) {
            errorLabel.setText("Kedua password belum sama.");
            return;
        }
        String problem = Accounts.passwordProblem(password);
        if (problem != null) {
            errorLabel.setText(problem);
            return;
        }

        // Hash bcrypt sengaja lambat, jadi jangan di thread layar.
        Task<Boolean> registration = new Task<>() {
            @Override
            protected Boolean call() throws SQLException {
                if (!userDao.findByName(username).isEmpty()) return false;
                userDao.registerUser(new User(username, BCrypt.hashpw(password, BCrypt.gensalt())));
                return true;
            }
        };
        registration.setOnSucceeded(e -> {
            setBusy(false);
            if (registration.getValue()) openLogin(username);
            else errorLabel.setText("Username \"" + username + "\" sudah dipakai. Pilih yang lain.");
        });
        registration.setOnFailed(e -> {
            setBusy(false);
            AppLog.error("Gagal mendaftarkan pengguna", registration.getException());
            errorLabel.setText("Akun belum tersimpan. Coba lagi.");
        });
        setBusy(true);
        Thread worker = new Thread(registration, "pinnacle-register");
        worker.setDaemon(true);
        worker.start();
    }

    private void setBusy(boolean busy) {
        registerButton.setDisable(busy);
        loginLink.setDisable(busy);
        registerButton.setText(busy ? "Membuat akun…" : "Daftar");
        if (busy) errorLabel.setText("");
    }

    @FXML
    private void navigateToLogin() {
        openLogin(null);
    }

    /** @param registered username yang baru dibuat, atau null bila pengguna hanya pindah halaman. */
    private void openLogin(String registered) {
        try {
            FXMLLoader loader = new FXMLLoader(ToDoListApplication.class.getResource("login.fxml"));
            Parent root = loader.load();
            if (registered != null) loader.<LoginController>getController().showRegistered(registered);
            ToDoListApplication.show(root, "Pinnacle - Masuk");
        } catch (Exception e) {
            AppLog.error("Gagal membuka halaman login", e);
            DialogUtil.showFailure("Halaman masuk tidak bisa dibuka");
        }
    }
}
