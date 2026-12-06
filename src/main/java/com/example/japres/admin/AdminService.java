package com.example.japres.admin;

import com.example.japres.admin.AdminModels.*;
import com.example.japres.common.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AdminService {

    // format yang dipake di excel dan di layar: tanggal DD/MM/YYYY, jam H:mm (07:00
    // atau 7:00 dua-duanya bisa)
    private static final DateTimeFormatter TANGGAL = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final DateTimeFormatter JAM = DateTimeFormatter.ofPattern("H:mm");
    private static final DateTimeFormatter JAM_TAMPIL = DateTimeFormatter.ofPattern("HH:mm");

    private static final List<String> HARI = List.of("Senin", "Selasa", "Rabu", "Kamis", "Jumat");
    private static final List<String> JENIS_UJIAN = List.of("UTS", "UAS");

    private final JdbcTemplate jdbc;

    public AdminService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // dashboard

    public Ringkasan ringkasan() {
        return new Ringkasan(hitung("mahasiswa"), hitung("dosen"), hitung("mata_kuliah"),
                hitung("jadwal_kuliah") + hitung("jadwal_ujian"));
    }

    // nama tabel di sini dari kode sendiri (bukan input user), jadi aman ditempel
    // ke sql
    private long hitung(String tabel) {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM " + tabel, Long.class);
        return n == null ? 0 : n;
    }

    public List<Riwayat> riwayat() {
        return jdbc.query("""
                SELECT jenis, to_char(waktu, 'DD/MM/YYYY') AS tanggal, status, berhasil, duplikat
                FROM riwayat_import
                ORDER BY waktu DESC, id DESC
                LIMIT 5
                """,
                (rs, i) -> new Riwayat(rs.getString("jenis"), rs.getString("tanggal"),
                        rs.getString("status"), rs.getInt("berhasil"), rs.getInt("duplikat")));
    }

    // data master

    public List<Map<String, Object>> semua(JenisData jenis) {
        return jdbc.query("SELECT * FROM " + jenis.tabel() + " ORDER BY " + jenis.kunci(),
                (rs, i) -> baris(rs, jenis.kolom()));
    }

    // ubah satu baris database jadi Map. password sengaja nggak dikirim ke browser.
    private static Map<String, Object> baris(ResultSet rs, List<String> kolom) throws SQLException {
        Map<String, Object> hasil = new LinkedHashMap<>();
        for (String k : kolom) {
            if (k.equals("password"))
                continue;
            Object v = rs.getObject(k);
            if (v instanceof Time t) {
                hasil.put(k, t.toLocalTime().format(JAM_TAMPIL));
            } else if (v instanceof Date d) {
                hasil.put(k, d.toLocalDate().format(TANGGAL));
            } else {
                hasil.put(k, v);
            }
        }
        return hasil;
    }

    @Transactional
    public void tambah(JenisData jenis, Map<String, String> isian) {
        Map<String, String> rec = bersihkan(isian, jenis);
        String error = validasi(jenis, rec);
        if (error != null)
            throw new ApiException(HttpStatus.BAD_REQUEST, error);

        try {
            insert(jenis, rec);
        } catch (DataIntegrityViolationException e) {
            // kena unique (kunci atau email udah ada) atau foreign key (ID_Admin / ID_Kelas
            // nggak ada)
            throw new ApiException(HttpStatus.CONFLICT,
                    rec.get(jenis.kunci()) + " udah ada, atau data yang dirujuk nggak ditemukan.");
        }
    }

    @Transactional
    public void hapus(JenisData jenis, String kunci) {
        int n;
        try {
            n = jdbc.update("DELETE FROM " + jenis.tabel() + " WHERE " + jenis.kunci() + " = ?", kunci);
        } catch (DataIntegrityViolationException e) {
            // masih dipake tabel lain (misal mahasiswa yang udah punya kelompok)
            throw new ApiException(HttpStatus.CONFLICT,
                    "data " + kunci + " masih dipake data lain, jadi belum bisa dihapus.");
        }
        if (n == 0)
            throw new ApiException(HttpStatus.NOT_FOUND, "data " + kunci + " nggak ditemukan.");
    }

    // import excel

    /**
     * semua baris dicek dulu. kalau ada satu aja yang salah, nggak ada yang
     * disimpen.
     * baris yang kuncinya udah ada di database (atau dobel di file) dilewati
     * sebagai duplikat.
     */
    @Transactional
    public HasilImport impor(JenisData jenis, List<Map<String, String>> baris) {
        // ambil semua kunci yang udah ada sekali aja, biar nggak query ke database tiap
        // baris
        Set<String> sudahAda = new HashSet<>(
                jdbc.queryForList("SELECT " + jenis.kunci() + " FROM " + jenis.tabel(), String.class));

        List<Map<String, String>> siapSimpan = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        int duplikat = 0;

        for (int i = 0; i < baris.size(); i++) {
            Map<String, String> rec = bersihkan(baris.get(i), jenis);
            if (rec.values().stream().allMatch(String::isEmpty))
                continue; // baris kosong, lewati

            String error = validasi(jenis, rec);
            if (error != null) {
                errors.add("baris " + (i + 2) + ": " + error); // +2 karena baris 1 di excel itu header
                continue;
            }

            // add() balikin false kalau kunci udah ada, berarti duplikat
            if (!sudahAda.add(rec.get(jenis.kunci()))) {
                duplikat++;
                continue;
            }
            siapSimpan.add(rec);
        }

        if (!errors.isEmpty()) {
            // return biasa (bukan throw) biar riwayat "Gagal" tetap kesimpen
            catatRiwayat(jenis, "Gagal", 0, duplikat);
            return new HasilImport(0, duplikat, errors);
        }

        try {
            for (Map<String, String> rec : siapSimpan)
                insert(jenis, rec);
        } catch (DataIntegrityViolationException e) {
            // throw bikin @Transactional rollback, jadi semua baris batal masuk
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "impor dibatalkan. ada data yang nggak cocok sama tabel lain (misalnya ID_Admin atau ID_Kelas).");
        }

        catatRiwayat(jenis, "Berhasil", siapSimpan.size(), duplikat);
        return new HasilImport(siapSimpan.size(), duplikat, List.of());
    }

    private void catatRiwayat(JenisData jenis, String status, int berhasil, int duplikat) {
        jdbc.update("INSERT INTO riwayat_import (jenis, status, berhasil, duplikat) VALUES (?, ?, ?, ?)",
                jenis.label(), status, berhasil, duplikat);
    }

    // helper

    // ambil cuma kolom yang dibutuhkan, rapiin spasi, dan isi "" kalau kolomnya
    // nggak ada
    private static Map<String, String> bersihkan(Map<String, String> asal, JenisData jenis) {
        Map<String, String> hasil = new LinkedHashMap<>();
        for (String k : jenis.kolom()) {
            String v = asal.get(k);
            hasil.put(k, v == null ? "" : v.trim());
        }
        return hasil;
    }

    // masukin satu baris ke database. tanggal, jam, dan angka diubah dulu ke tipe
    // yang bener.
    private void insert(JenisData jenis, Map<String, String> rec) {
        List<String> kolom = jenis.kolom();
        String daftarKolom = String.join(", ", kolom);
        String tanda = String.join(", ", Collections.nCopies(kolom.size(), "?"));
        Object[] nilai = kolom.stream().map(k -> konversi(k, rec.get(k))).toArray();
        jdbc.update("INSERT INTO " + jenis.tabel() + " (" + daftarKolom + ") VALUES (" + tanda + ")", nilai);
    }

    private static Object konversi(String kolom, String nilai) {
        return switch (kolom) {
            case "tanggal_ujian" -> Date.valueOf(LocalDate.parse(nilai, TANGGAL));
            case "jam_mulai", "jam_selesai" -> Time.valueOf(LocalTime.parse(nilai, JAM));
            case "sks" -> Integer.parseInt(nilai);
            default -> nilai;
        };
    }

    // cek satu baris. balikin pesan error, atau null kalau udah aman.
    private String validasi(JenisData jenis, Map<String, String> r) {
        for (String k : jenis.kolom()) {
            if (r.get(k).isEmpty())
                return "kolom " + k + " nggak boleh kosong.";
        }

        switch (jenis) {
            case MAHASISWA -> {
                if (!r.get("npm").matches("\\d{10}"))
                    return "NPM " + r.get("npm") + " harus 10 digit angka.";
                return cekEmailDanAdmin(r);
            }
            case DOSEN -> {
                return cekEmailDanAdmin(r);
            }
            case MATA_KULIAH -> {
                int sks = angka(r.get("sks"));
                if (sks < 1 || sks > 9)
                    return "SKS " + r.get("sks") + " harus angka 1 sampai 9.";
            }
            case JADWAL_KULIAH -> {
                if (!HARI.contains(r.get("hari")))
                    return "hari " + r.get("hari") + " nggak valid.";
                if (!adaDi("kelas", "id_kelas", r.get("id_kelas")))
                    return "ID_Kelas " + r.get("id_kelas") + " nggak ditemukan.";
                return cekJam(r.get("jam_mulai"), r.get("jam_selesai"));
            }
            case JADWAL_UJIAN -> {
                if (!JENIS_UJIAN.contains(r.get("jenis_ujian")))
                    return "jenis ujian harus UTS atau UAS.";
                if (!tanggalValid(r.get("tanggal_ujian")))
                    return "tanggal " + r.get("tanggal_ujian") + " harus format DD/MM/YYYY.";
                if (!adaDi("kelas", "id_kelas", r.get("id_kelas")))
                    return "ID_Kelas " + r.get("id_kelas") + " nggak ditemukan.";
                return cekJam(r.get("jam_mulai"), r.get("jam_selesai"));
            }
        }
        return null;
    }

    private String cekEmailDanAdmin(Map<String, String> r) {
        if (!r.get("email").matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))
            return "email " + r.get("email") + " nggak valid.";
        if (!adaDi("admin", "id_admin", r.get("id_admin")))
            return "ID_Admin " + r.get("id_admin") + " nggak ditemukan.";
        return null;
    }

    private String cekJam(String mulai, String selesai) {
        if (!jamValid(mulai) || !jamValid(selesai))
            return "jam harus format HH:MM, contoh 07:00.";
        if (!LocalTime.parse(selesai, JAM).isAfter(LocalTime.parse(mulai, JAM)))
            return "jam selesai harus lebih besar dari jam mulai.";
        return null;
    }

    private boolean adaDi(String tabel, String kolom, String nilai) {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM " + tabel + " WHERE " + kolom + " = ?", Long.class, nilai);
        return n != null && n > 0;
    }

    private static boolean tanggalValid(String v) {
        try {
            LocalDate.parse(v, TANGGAL);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static boolean jamValid(String v) {
        try {
            LocalTime.parse(v, JAM);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static int angka(String v) {
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}