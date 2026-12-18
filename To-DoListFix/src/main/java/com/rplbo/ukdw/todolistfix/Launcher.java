package com.rplbo.ukdw.todolistfix;

/**
 * Titik masuk untuk aplikasi terpaket (jpackage). JavaFX menolak dijalankan dari classpath
 * bila main class langsung extends Application, jadi kita lewat kelas biasa ini.
 */
public final class Launcher {
    private Launcher() {}

    public static void main(String[] args) {
        ToDoListApplication.main(args);
    }
}
