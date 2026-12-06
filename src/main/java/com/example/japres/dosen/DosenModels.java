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

    /** Mahasiswa yang mengambil mata kuliah tugas besar ini (untuk memilih anggota). idKelompok null = belum punya kelompok. */
    public record Peserta(String npm, String nama, String kelas, String idKelompok, String namaKelompok) {}

    // ---------------------------------------------------------------- halaman Jadwal & Penjadwalan
    // Semua tanggal di bawah memakai format ISO (2026-12-09) supaya mudah dipetakan ke kolom kalender.

    /** Jadwal mengajar Dosen sendiri pada minggu yang ditampilkan (filter "Jadwal Kelas"). */
    public record KelasDosen(String tanggal, String hari, String mulai, String selesai, String ruangan,
                             String mataKuliah, String kelas) {}

    /** Rentang waktu saat kelompok / Dosen tidak bisa presentasi (filter "Ada Mahasiswa Bentrok / Tidak Bisa"). */
    public record SlotSibuk(String tanggal, String mulai, String selesai, String alasan) {}

    /** Presentasi kelompok-kelompok tugas besar ini pada minggu yang ditampilkan (filter "Slot Presentasi"). */
    public record SlotPresentasi(String idKelompok, String nomor, String tanggal, String hari, String mulai,
                                 String selesai, String ruangan) {}

    /** jumlahPresentasi = jadwal presentasi di SELURUH tugas besar (bukan hanya minggu ini); > 0 berarti durasi terkunci. */
    public record DataJadwal(String idTugasBesar, int durasi, int jumlahPresentasi, String senin, List<String> tanggal,
                             List<KelasDosen> kelasDosen, List<SlotSibuk> sibuk, List<SlotPresentasi> presentasi) {}
}
