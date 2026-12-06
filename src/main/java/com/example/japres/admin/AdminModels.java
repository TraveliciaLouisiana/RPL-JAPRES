package com.example.japres.admin;

import java.util.List;
import java.util.Map;

/** bentuk data (JSON) yang dipake halaman admin. */
public final class AdminModels {

    private AdminModels() {
    }

    /** angka buat 4 kartu di dashboard. */
    public record Ringkasan(long mahasiswa, long dosen, long mataKuliah, long dataJadwal) {
    }

    /** satu baris riwayat import. */
    public record Riwayat(String jenis, String tanggal, String status, int berhasil, int duplikat) {
    }

    /**
     * isi body waktu import: semua baris dari file excel (udah dibaca di browser).
     */
    public record ImportRequest(List<Map<String, String>> rows) {
    }

    /** hasil import yang dikirim balik ke browser. */
    public record HasilImport(int berhasil, int duplikat, List<String> errors) {
    }
}