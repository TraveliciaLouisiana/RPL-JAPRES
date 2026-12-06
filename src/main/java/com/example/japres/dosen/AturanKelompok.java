package com.example.japres.dosen;

import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Aturan pembuatan kelompok oleh Dosen. Sengaja dibuat TANPA database (fungsi murni),
 * supaya bisa diuji white-box dengan JUnit biasa (lihat AturanKelompokTest).
 *
 * Pola id kelompok mengikuti data.sql: "KLP-" + singkatan mata kuliah + "-" + nomor 2 digit, mis. "KLP-RPL-04".
 */
public final class AturanKelompok {

    private AturanKelompok() {}

    private static final Pattern POLA_ID = Pattern.compile("^(KLP-[A-Z0-9]+-)(\\d+)$");

    /** "Rekayasa Perangkat Lunak" -> "RPL" (huruf pertama setiap kata, huruf besar). */
    public static String singkatan(String namaMk) {
        if (namaMk == null || namaMk.isBlank()) {
            throw new IllegalArgumentException("Nama mata kuliah kosong.");
        }
        StringBuilder sb = new StringBuilder();
        for (String kata : namaMk.trim().split("\\s+")) {
            char c = kata.charAt(0);
            if (Character.isLetterOrDigit(c)) {
                sb.append(Character.toUpperCase(c));
            }
        }
        return sb.toString();
    }

    private static final Pattern POLA_NAMA = Pattern.compile("^\\s*kelompok\\s+(\\d+)\\s*$", Pattern.CASE_INSENSITIVE);

    /**
     * Nomor kelompok baru di SATU tugas besar: nomor terbesar dari nama "Kelompok N" + 1.
     * Nama dengan format lain diabaikan. Tugas besar tanpa kelompok -> 1.
     */
    public static int nomorBaru(List<String> namaKelompok) {
        int terbesar = 0;
        for (String nama : namaKelompok) {
            Matcher m = POLA_NAMA.matcher(nama == null ? "" : nama);
            if (!m.matches()) {
                continue;
            }
            int n = Integer.parseInt(m.group(1));
            if (n > terbesar) {
                terbesar = n;
            }
        }
        return terbesar + 1;
    }

    /**
     * Menentukan id kelompok baru yang belum dipakai di tabel kelompok.
     * - Awalan diambil dari kelompok yang sudah ada di tugas besar ini (pola KLP-XXX-nn);
     *   bila belum ada, dibuat dari singkatan mata kuliah: "KLP-" + singkatan + "-".
     * - Nomor id dicoba mulai dari {@code nomor}; bila id itu sudah dipakai (mis. oleh tugas besar
     *   semester lain dengan singkatan sama), nomor dinaikkan sampai ketemu id yang kosong.
     * Nomor id minimal 2 digit (01, 02, ..., 10). Nomor id boleh berbeda dari nomor pada nama "Kelompok N".
     */
    public static String idBaru(List<String> idDiTugasBesar, String namaMk, int nomor, Set<String> idTerpakai) {
        String awalan = null;
        for (String id : idDiTugasBesar) {
            Matcher m = POLA_ID.matcher(id);
            if (m.matches()) {
                awalan = m.group(1);
                break;
            }
        }
        if (awalan == null) {
            awalan = "KLP-" + singkatan(namaMk) + "-";
        }
        int n = nomor;
        while (idTerpakai.contains(awalan + String.format("%02d", n))) {
            n++;
        }
        return awalan + String.format("%02d", n);
    }

    /**
     * Boleh menambah kelompok? Ditolak bila kelompok sudah dikunci (mahasiswa sudah tidak bisa memilih kelompok).
     * Kelompok baru boleh kosong: Dosen membuat kelompok dulu, lalu mahasiswa yang mengisi.
     * Mengembalikan null bila boleh, atau pesan penolakan.
     */
    public static String cekTambah(boolean dikunci) {
        if (dikunci) {
            return "Kelompok sudah dikunci, sehingga tidak dapat menambah kelompok baru.";
        }
        return null;
    }

    public static final int KUOTA_MIN = 1;
    public static final int KUOTA_MAKS = 20;        // asumsi batas wajar, bukan aturan SRS

    /**
     * Boleh mengubah kuota (jumlah anggota maksimal per kelompok, sama untuk semua kelompok)?
     * Kuota baru tidak boleh lebih kecil dari kelompok yang anggotanya paling banyak,
     * supaya tidak ada kelompok yang tiba-tiba "melebihi kuota". Mengembalikan null bila boleh.
     */
    public static String cekKuota(int kuotaBaru, int anggotaTerbanyak) {
        if (kuotaBaru < KUOTA_MIN) {
            return "Kuota minimal " + KUOTA_MIN + " anggota per kelompok.";
        }
        if (kuotaBaru > KUOTA_MAKS) {
            return "Kuota maksimal " + KUOTA_MAKS + " anggota per kelompok.";
        }
        if (kuotaBaru < anggotaTerbanyak) {
            return "Ada kelompok yang sudah berisi " + anggotaTerbanyak + " anggota, sehingga kuota tidak boleh kurang dari "
                    + anggotaTerbanyak + ". Keluarkan anggotanya terlebih dahulu.";
        }
        return null;
    }

    /**
     * Boleh mengubah isi kelompok (hapus kelompok, keluarkan anggota)? Hanya selama kelompok belum dikunci;
     * Dosen bisa membuka kunci dulu. Mengembalikan null bila boleh.
     */
    public static String cekUbah(boolean dikunci) {
        if (dikunci) {
            return "Kelompok sudah dikunci. Buka kunci kelompok terlebih dahulu untuk mengubahnya.";
        }
        return null;
    }

    /**
     * Boleh memasukkan / memindahkan mahasiswa ke kelompok ini? Mengembalikan null bila boleh.
     * Mahasiswa yang sudah ada di kelompok lain pada tugas besar yang sama akan dipindahkan
     * (satu mahasiswa hanya boleh di satu kelompok per mata kuliah).
     *
     * @param terdaftar      mahasiswa mengambil mata kuliah ini (FRS) pada semester tugas besar
     * @param sudahDiSini    mahasiswa sudah menjadi anggota kelompok tujuan
     * @param jumlahAnggota  jumlah anggota kelompok tujuan saat ini
     */
    public static String cekMasukkan(boolean dikunci, boolean terdaftar, boolean sudahDiSini, int jumlahAnggota, int kuota) {
        if (dikunci) {
            return cekUbah(true);
        }
        if (!terdaftar) {
            return "Mahasiswa ini tidak mengambil mata kuliah ini pada semester tersebut.";
        }
        if (sudahDiSini) {
            return "Mahasiswa ini sudah menjadi anggota kelompok tersebut.";
        }
        if (jumlahAnggota >= kuota) {
            return "Kelompok sudah penuh (kuota " + kuota + " anggota).";
        }
        return null;
    }
}
