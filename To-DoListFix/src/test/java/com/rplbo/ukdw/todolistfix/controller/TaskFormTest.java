package com.rplbo.ukdw.todolistfix.controller;

import com.rplbo.ukdw.todolistfix.controller.TaskForm.Field;
import com.rplbo.ukdw.todolistfix.model.Kategori;
import com.rplbo.ukdw.todolistfix.model.Task;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/** Form tambah dan form edit memakai aturan yang sama. */
class TaskFormTest {

    private static final LocalDate DATE = LocalDate.of(2027, 1, 12);
    private static final Kategori PROJECT = new Kategori(7, "Kopi Senja", "", 1);

    private static Task saved(LocalDateTime deadline, Integer projectId) {
        return new Task(3, "Lama", "Catatan", projectId, null, false, 1, deadline, "Belum Selesai");
    }

    private static Field problem(TaskForm form, Task task) {
        String before = task.getJudul();
        Field field = assertThrows(TaskForm.InvalidException.class, () -> form.applyTo(task)).field();
        assertEquals(before, task.getJudul(), "tugas tidak boleh berubah bila isian salah");
        return field;
    }

    @Test
    void sameRulesApplyToNewAndEditedTasks() {
        for (Task task : new Task[]{new Task(), saved(DATE.atStartOfDay(), 7)}) {
            assertEquals(Field.JUDUL, problem(new TaskForm("  ", "", DATE, PROJECT, true, "", false), task));
            assertEquals(Field.DEADLINE, problem(new TaskForm("Logo", "", null, PROJECT, true, "", false), task));
            assertEquals(Field.PROYEK, problem(new TaskForm("Logo", "", DATE, null, true, "", false), task));
            assertEquals(Field.ESTIMASI, problem(new TaskForm("Logo", "", DATE, PROJECT, true, "banyak", false), task));
            assertEquals(Field.ESTIMASI, problem(new TaskForm("Logo", "", DATE, PROJECT, true, "201", false), task));
        }
    }

    @Test
    void validInputIsTrimmedAndCopied() throws Exception {
        Task task = new Task();
        new TaskForm("  Logo ", " Dua opsi ", DATE, PROJECT, true, "2,5", true).applyTo(task);
        assertEquals("Logo", task.getJudul());
        assertEquals("Dua opsi", task.getDeskripsi());
        assertEquals(DATE, task.getDeadline().toLocalDate());
        assertEquals(7, task.getKategoriId());
        assertEquals("Kopi Senja", task.getNamaKategori());
        assertEquals(2.5, task.getEstimasiJam());
        assertTrue(task.isPrioritas());
    }

    @Test
    void projectIsOptionalUntilTheUserHasOne() {
        assertDoesNotThrow(() -> new TaskForm("Logo", "", DATE, null, false, "", false).applyTo(new Task()));
    }

    @Test
    void oldTasksWithoutDeadlineOrProjectCanStillBeSaved() throws Exception {
        Task task = saved(null, null);
        new TaskForm("Baru", null, null, null, true, "", false).applyTo(task);
        assertEquals("Baru", task.getJudul());
        assertNull(task.getDeadline());
        assertNull(task.getKategoriId());
    }

    @Test
    void deadlinesLastUntilTheEndOfTheChosenDay() throws Exception {
        Task fresh = new Task(), moved = saved(DATE.minusDays(3).atStartOfDay(), 7);
        for (Task task : new Task[]{fresh, moved}) {
            new TaskForm("Logo", "", DATE, PROJECT, true, "", false).applyTo(task);
            assertEquals(DATE.atTime(23, 59), task.getDeadline());
        }
    }

    @Test
    void savedTimeSurvivesWhenTheDateIsUnchanged() throws Exception {
        LocalDateTime afternoon = DATE.atTime(15, 30);
        Task task = saved(afternoon, 7);
        new TaskForm("Logo", "", DATE, PROJECT, true, "", false).applyTo(task);
        assertEquals(afternoon, task.getDeadline());
    }
}
