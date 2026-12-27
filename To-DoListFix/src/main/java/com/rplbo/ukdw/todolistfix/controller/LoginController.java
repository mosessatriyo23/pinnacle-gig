package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.ToDoListApplication;
import com.rplbo.ukdw.todolistfix.dao.UserDAO;
import com.rplbo.ukdw.todolistfix.dao.UserDAOManager;
import com.rplbo.ukdw.todolistfix.model.User;
import com.rplbo.ukdw.todolistfix.util.AppLog;
import com.rplbo.ukdw.todolistfix.util.DialogUtil;
import com.rplbo.ukdw.todolistfix.util.SessionHelper;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import org.mindrot.jbcrypt.BCrypt;

import java.sql.SQLException;

public class LoginController {

    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private CheckBox rememberCheck;
    @FXML private Button loginButton;
    @FXML private Hyperlink registerLink;
    @FXML private Label errorLabel;

    private final UserDAO userDao = new UserDAOManager();

    @FXML
    private void navigateToRegister() {
        open("register.fxml", "Halaman daftar tidak bisa dibuka");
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
        Task<User> check = new Task<>() {
            @Override
            protected User call() throws SQLException {
                for (User user : userDao.findByName(username)) {
                    if (BCrypt.checkpw(password, user.getPassword())) return user;
                }
                return null;
            }
        };
        check.setOnSucceeded(e -> {
            setBusy(false);
            User user = check.getValue();
            if (user == null) {
                showMessage("Username atau password salah.", false);
                return;
            }
            SessionHelper.login(user.getId(), remember);
            open("todolist.fxml", "Dashboard tidak bisa dibuka");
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

    private void open(String fxml, String failure) {
        try {
            Parent root = FXMLLoader.load(ToDoListApplication.class.getResource(fxml));
            loginButton.getScene().setRoot(root);
        } catch (Exception e) {
            AppLog.error("Gagal membuka " + fxml, e);
            DialogUtil.showFailure(failure);
        }
    }

    public void onCloseLogin(MouseEvent mouseEvent) {
        ToDoListApplication.requestExit();
    }
}
