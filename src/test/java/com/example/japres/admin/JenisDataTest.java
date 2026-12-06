package com.example.japres.admin;

import com.example.japres.common.ApiException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * ini uji whitebox buat JenisData (gapake Spring / database).
 * yang diuji: (1) kode ditemukan di loop, (2) kode tidak ada -> throw 404.
 *
 * ./gradlew test --tests "com.example.japres.admin.JenisDataTest"
 */
class JenisDataTest {

    @Test
    void kodeYangAdaDikembalikanJenisYangBenar() {
        assertEquals(JenisData.MATA_KULIAH, JenisData.dari("mata-kuliah"));
        assertEquals(JenisData.KELAS, JenisData.dari("kelas"));
    }

    @Test
    void kodeYangTidakAdaMelemparNotFound() {
        ApiException e = assertThrows(ApiException.class, () -> JenisData.dari("tidak-ada"));
        assertEquals(404, e.getStatus().value());
    }
}