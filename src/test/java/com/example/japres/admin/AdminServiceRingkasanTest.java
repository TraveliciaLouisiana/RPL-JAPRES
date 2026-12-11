package com.example.japres.admin;

import com.example.japres.admin.AdminModels.Ringkasan;
import com.example.japres.admin.AdminModels.Riwayat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * pengujian white-box buat bagian ringkasan() dan riwayat() di AdminService.
 * ini mastiin query count kepanggil per tabel dan hasilnya dijumlahin bener.
 * riwayat() juga dicek balikannya (FakeJdbc balikin list kosong).
 *
 * ./gradlew test --tests "com.example.japres.admin.AdminServiceRingkasanTest"
 */
class AdminServiceRingkasanTest {

    private FakeJdbc db;
    private AdminService service;

    @BeforeEach
    void siapkan() {
        db = new FakeJdbc();
        service = new AdminService(db);
    }

    @Test // semua count 0 (default) -> ringkasan nol semua
    void ringkasan_semuaNol() {
        Ringkasan r = service.ringkasan();
        assertEquals(0, r.mahasiswa());
        assertEquals(0, r.dosen());
        assertEquals(0, r.mataKuliah());
        assertEquals(0, r.dataJadwal()); // jadwal kuliah + jadwal ujian
    }

    @Test // count di-set per tabel, dataJadwal = jadwal_kuliah + jadwal_ujian
    void ringkasan_penjumlahanBenar() {
        db.setCount("mahasiswa", 10);
        db.setCount("dosen", 3);
        db.setCount("mata_kuliah", 7);
        db.setCount("jadwal_kuliah", 4);
        db.setCount("jadwal_ujian", 2);

        Ringkasan r = service.ringkasan();
        assertEquals(10, r.mahasiswa());
        assertEquals(3, r.dosen());
        assertEquals(7, r.mataKuliah());
        assertEquals(6, r.dataJadwal()); // 4 + 2
    }

    @Test // riwayat() manggil query dan balikin list (kosong dari FakeJdbc)
    void riwayat_balikListKosong() {
        List<Riwayat> r = service.riwayat();
        assertNotNull(r);
        assertTrue(r.isEmpty());
    }
}