package com.rplbo.ukdw.todolistfix.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class AiServiceTest {

    @AfterEach
    void tearDown() {
        AiService.useTransportForTests(null);
    }

    @Test
    void decisionIsReadFromTheStartOfTheAnswer() {
        assertEquals(Optional.of(true), AiService.parsePriority("PRIORITAS - deadline tidak bisa mundur"));
        assertEquals(Optional.of(true), AiService.parsePriority("[PRIORITAS] - Tidak ada waktu cadangan."));
        assertEquals(Optional.of(true), AiService.parsePriority("**Prioritas** - klien menunggu"));
        assertEquals(Optional.of(false), AiService.parsePriority("TIDAK PRIORITAS - belum masuk daftar prioritas"));
        assertEquals(Optional.of(false), AiService.parsePriority("[TIDAK PRIORITAS] - masih longgar"));
    }

    @Test
    void unclearAnswerIsNotADecision() {
        assertEquals(Optional.empty(), AiService.parsePriority("Tugas ini sebaiknya jadi prioritas."));
        assertEquals(Optional.empty(), AiService.parsePriority("[PRIORITAS/TIDAK PRIORITAS] - tergantung klien"));
        assertEquals(Optional.empty(), AiService.parsePriority("Prioritas: tidak"));
        assertEquals(Optional.empty(), AiService.parsePriority("Prioritaskan komunikasi"));
        assertEquals(Optional.empty(), AiService.parsePriority(null));
    }

    @Test
    void failuresAreExceptionsWithAMessageForUsers() {
        AiService.useTransportForTests(prompt -> { throw new RuntimeException("https://rahasia.example gagal"); });
        AiException e = assertThrows(AiException.class, () -> AiService.suggestTask("Logo", ""));
        assertFalse(e.getMessage().contains("rahasia"), e.getMessage());
        assertEquals(e.getMessage(), AiService.errorMessage(e));

        AiService.useTransportForTests(prompt -> "  ");
        assertThrows(AiException.class, () -> AiService.suggestTask("Logo", ""));
    }
}
