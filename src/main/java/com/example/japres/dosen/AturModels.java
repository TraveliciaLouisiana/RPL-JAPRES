package com.example.japres.dosen;

import java.util.List;

/** Bentuk data (JSON) halaman "Kelas & Pengawas" dosen. */
public final class AturModels {

    private AturModels() {}

    /** Satu kelas (A / B) dari mata kuliah yang diberikan ke dosen. dikonfirmasi = sudah dikonfirmasi dosen. */
    public record KelasAtur(String idKelas, String kode, String nama, int sks, String kelas, boolean dikonfirmasi) {}

    /** Satu sesi ujian yang boleh diawasi. key = kode mata kuliah + jenis, mis. "AIF233101-UTS" (kelas A & B satu sesi). */
    public record SesiUjian(String key, String jenis, String tanggal, String mulai, String selesai,
                            String kode, String nama) {}

    /** sudahKonfirmasi = dosen sudah pernah menyimpan konfirmasi kelas untuk semester ini. */
    public record DataAtur(String semester, boolean sudahKonfirmasi, List<KelasAtur> kelas,
                           List<SesiUjian> sesiUjian, List<String> awas) {}

    /** Isi tombol "Konfirmasi & Lanjut ke Dasbor" di form pertama: id kelas yang dicentang. */
    public record SimpanKelasRequest(List<String> kelas) {}

    /** Isi tombol "Simpan jadwal mengawas": key sesi ujian yang diawasi. */
    public record SimpanAwasRequest(List<String> awas) {}
}