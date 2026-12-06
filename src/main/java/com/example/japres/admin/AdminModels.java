package com.example.japres.admin;

import java.util.List;
import java.util.Map;

/** bentuk data (JSON) yang dipake halaman admin. */
public final class AdminModels {

    private AdminModels() {
    }

    public record Ringkasan(long mahasiswa, long dosen, long mataKuliah, long dataJadwal) {
    }

    public record Riwayat(String jenis, String tanggal, String status, int berhasil, int duplikat) {
    }

    public record ImportRequest(List<Map<String, String>> rows) {
    }

    public record HasilImport(int berhasil, int duplikat, List<String> errors) {
    }
}