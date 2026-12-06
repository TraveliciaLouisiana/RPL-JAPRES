package com.example.japres.admin;

import com.example.japres.common.ApiException;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * daftar data yang bisa diurus admin.
 * kode = bagian URL, contoh /api/admin/mata-kuliah
 * kolom = kolom yang ada di template excel (huruf kecil).
 * id_admin dan password nggak ada di sini, karena diisi otomatis sama server.
 *
 * urutan impor yang aman: mata-kuliah -> dosen -> kelas -> mahasiswa -> jadwal-kuliah -> jadwal-ujian
 */
public enum JenisData {

    MAHASISWA("mahasiswa", "mahasiswa", "npm", "Data Mahasiswa",
            List.of("npm", "nama", "email", "kode_mk")),

    DOSEN("dosen", "dosen", "nid", "Data Dosen",
            List.of("nid", "nama", "email")),

    MATA_KULIAH("mata-kuliah", "mata_kuliah", "kode_mk", "Data Mata Kuliah",
            List.of("kode_mk", "nama_mk", "sks")),

    // id_kelas dibikin otomatis dari kode_mk + nama_kelas, contoh AIF233101-A
    KELAS("kelas", "kelas", "id_kelas", "Data Kelas",
            List.of("kode_mk", "nama_kelas", "semester", "nid")),

    JADWAL_KULIAH("jadwal-kuliah", "jadwal_kuliah", "id_jadwal_kuliah", "Jadwal Kuliah",
            List.of("id_jadwal_kuliah", "hari", "ruangan", "jam_mulai", "jam_selesai", "id_kelas")),

    JADWAL_UJIAN("jadwal-ujian", "jadwal_ujian", "id_jadwal_ujian", "Jadwal Ujian",
            List.of("id_jadwal_ujian", "jenis_ujian", "tanggal_ujian", "jam_mulai", "jam_selesai", "id_kelas"));

    private final String kode;
    private final String tabel;
    private final String kunci; // kolom primary key
    private final String label; // nama yang tampil di riwayat import
    private final List<String> kolom;

    JenisData(String kode, String tabel, String kunci, String label, List<String> kolom) {
        this.kode = kode;
        this.tabel = tabel;
        this.kunci = kunci;
        this.label = label;
        this.kolom = kolom;
    }

    public String kode() {
        return kode;
    }

    public String tabel() {
        return tabel;
    }

    public String kunci() {
        return kunci;
    }

    public String label() {
        return label;
    }

    public List<String> kolom() {
        return kolom;
    }

    /** cari jenis data dari bagian URL. kalau nggak ada, balikin 404. */
    public static JenisData dari(String kode) {
        for (JenisData j : values()) {
            if (j.kode.equals(kode))
                return j;
        }
        throw new ApiException(HttpStatus.NOT_FOUND, "jenis data " + kode + " nggak dikenal.");
    }
}