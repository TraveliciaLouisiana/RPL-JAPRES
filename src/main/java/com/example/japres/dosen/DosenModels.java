package com.example.japres.dosen;

import java.util.List;

/** Bentuk data (JSON) yang dikirim backend ke halaman dosen. */
public final class DosenModels {

    private DosenModels() {}

    public record Profil(String nid, String nama, String email) {}

    /** Satu tugas besar dari mata kuliah yang diampu dosen. kelas = nama kelas yang diampu, mis. ["A", "B"]. */
    public record MataKuliah(String idTugasBesar, String kode, String singkatan, String nama, String semester,
                             List<String> kelas, int kuota, int durasi, boolean dikunci) {}

    public record Anggota(String npm, String nama, String kelas) {}

    public record JadwalPresentasi(String tanggal, String mulai, String selesai, String ruangan) {}

    public record Kelompok(String id, String nomor, String nama, List<Anggota> anggota, JadwalPresentasi jadwal) {}

    public record DataKelompok(String idTugasBesar, int kuota, boolean dikunci, List<Kelompok> kelompok) {}
}
