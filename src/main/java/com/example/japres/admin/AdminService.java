package com.example.japres.admin;

import com.example.japres.admin.AdminModels.HasilImport;
import com.example.japres.admin.AdminModels.Ringkasan;
import com.example.japres.admin.AdminModels.Riwayat;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AdminService {

    // format yang dipake di excel dan di layar: tanggal DD/MM/YYYY, jam H:mm (07:00atau 7:00 dua-duanya bisa)
    private static final DateTimeFormatter TANGGAL = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final DateTimeFormatter JAM = DateTimeFormatter.ofPattern("H:mm");
    private static final DateTimeFormatter JAM_TAMPIL = DateTimeFormatter.ofPattern("HH:mm");

    private static final List<String> HARI = List.of("Senin", "Selasa", "Rabu", "Kamis", "Jumat");
    private static final List<String> JENIS_UJIAN = List.of("UTS", "UAS");

    // mahasiswa: nampilin mata kuliah yang diambil (dari admin) dan kelas yang dipilih (dari FRS)
    private static final String SQL_MAHASISWA = """
            SELECT m.npm, m.nama, m.email,
                    COALESCE((SELECT string_agg(mk.kode_mk, ', ' ORDER BY mk.kode_mk)
                            FROM mahasiswa_mk mk WHERE mk.npm = m.npm), '-') AS mk_diambil,
                    COALESCE((SELECT string_agg(f.id_kelas, ', ' ORDER BY f.id_kelas)
                            FROM frs_mengambil f WHERE f.npm = m.npm), '-') AS kelas_dipilih
            FROM mahasiswa m
            ORDER BY m.npm
            """;

    // kelas: nampilin nama dosen pengampu biar admin nggak perlu lihat NID doang
    private static final String SQL_KELAS = """
            SELECT k.id_kelas, k.kode_mk, k.nama_kelas, k.semester, k.nid, d.nama AS nama_dosen
            FROM kelas k
            JOIN dosen d ON d.nid = k.nid
            ORDER BY k.id_kelas
            """;

    private final JdbcTemplate jdbc;

    /** satu perintah SQL yang udah siap. dikumpulin dulu, baru dijalanin. */
    private record Perintah(String sql, Object[] args) {
    }

    public AdminService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // DASHBOARD

    public Ringkasan ringkasan() {
        return new Ringkasan(hitung("mahasiswa"), hitung("dosen"), hitung("mata_kuliah"),
                hitung("jadwal_kuliah") + hitung("jadwal_ujian"));
    }

    // nama tabel di sini dari kode sendiri (bukan input user), jadi aman ditempel
    // ke SQL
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

    // DATA MASTER

    public List<Map<String, Object>> semua(JenisData jenis) {
        return switch (jenis) {
            case MAHASISWA -> jdbc.query(SQL_MAHASISWA,
                    (rs, i) -> baris(rs, List.of("npm", "nama", "email", "mk_diambil", "kelas_dipilih")));
            case KELAS -> jdbc.query(SQL_KELAS,
                    (rs, i) -> baris(rs,
                            List.of("id_kelas", "kode_mk", "nama_kelas", "semester", "nid", "nama_dosen")));
            default -> jdbc.query("SELECT * FROM " + jenis.tabel() + " ORDER BY " + jenis.kunci(),
                    (rs, i) -> baris(rs, jenis.kolom()));
        };
    }

    // ubah satu baris database jadi Map. tanggal dan jam dibikin format yang sama
    // kayak di excel.
    private static Map<String, Object> baris(ResultSet rs, List<String> kolom) throws SQLException {
        Map<String, Object> hasil = new LinkedHashMap<>();
        for (String k : kolom) {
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
    public void tambah(JenisData jenis, Map<String, String> isian, String adminId) {
        Map<String, String> rec = bersihkan(isian, jenis);
        String error = validasi(jenis, rec);
        if (error != null)
            throw new ApiException(HttpStatus.BAD_REQUEST, error);

        if (sudahAda(jenis, rec)) {
            throw new ApiException(HttpStatus.CONFLICT, pesanDuplikat(jenis, rec));
        }

        boolean profilAda = jenis == JenisData.MAHASISWA && adaDi("mahasiswa", "npm", rec.get("npm"));

        // email tidak boleh dipakai akun lain. kalau cuma nambah mata kuliah ke
        // mahasiswa lama, dilewati
        if (!profilAda && (jenis == JenisData.MAHASISWA || jenis == JenisData.DOSEN)
                && adaDi(jenis.tabel(), "email", rec.get("email"))) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "email " + rec.get("email") + " sudah dipakai akun lain.");
        }

        try {
            for (Perintah p : siapkan(jenis, rec, adminId, profilAda)) {
                jdbc.update(p.sql(), p.args());
            }
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "data nggak bisa disimpan. cek lagi data yang dirujuk (mata kuliah, dosen, kelas, atau admin).");
        }
    }

    // pesan duplikat yang bisa dibaca orang, bukan kunci internal kayak
    // 6182401060|AIF233501
    private static String pesanDuplikat(JenisData jenis, Map<String, String> r) {
        return switch (jenis) {
            case MAHASISWA -> "Mahasiswa " + r.get("npm") + " sudah mengambil mata kuliah " + r.get("kode_mk") + ".";
            case KELAS -> "Kelas " + kunciDari(jenis, r) + " sudah ada.";
            default -> kunciDari(jenis, r) + " sudah ada di sistem.";
        };
    }

    @Transactional
    public void hapus(JenisData jenis, String kunci) {
        try {
            if (jenis == JenisData.MAHASISWA) {
                // pilihan mata kuliah ikut dihapus, karena cuma data pelengkap mahasiswa
                jdbc.update("DELETE FROM mahasiswa_mk WHERE npm = ?", kunci);
            }
            int n = jdbc.update("DELETE FROM " + jenis.tabel() + " WHERE " + jenis.kunci() + " = ?", kunci);
            if (n == 0)
                throw new ApiException(HttpStatus.NOT_FOUND, "data " + kunci + " nggak ditemukan.");
        } catch (DataIntegrityViolationException e) {
            // masih dipake tabel lain (misal mahasiswa yang udah punya FRS, atau kelas yang
            // udah punya jadwal)
            throw new ApiException(HttpStatus.CONFLICT,
                    "data " + kunci + " masih dipake data lain, jadi belum bisa dihapus.");
        }
    }

    // UBAH DATA

    // kolom yang boleh diubah. kolom kunci (NPM, NID, kode MK, id kelas, id jadwal)
    // tidak pernah diubah.
    private static List<String> kolomUbah(JenisData jenis) {
        return switch (jenis) {
            case MAHASISWA, DOSEN -> List.of("nama", "email");
            case MATA_KULIAH -> List.of("nama_mk", "sks");
            case KELAS -> List.of("semester", "nid");
            case JADWAL_KULIAH -> List.of("hari", "ruangan", "jam_mulai", "jam_selesai", "id_kelas");
            case JADWAL_UJIAN -> List.of("jenis_ujian", "tanggal_ujian", "jam_mulai", "jam_selesai", "id_kelas");
        };
    }

    @Transactional
    public void ubah(JenisData jenis, String kunci, Map<String, String> isian) {
        List<String> kolom = kolomUbah(jenis);

        // rec berisi kunci dari URL + kolom yang boleh diubah, lalu dicek dengan aturan
        // yang sama seperti tambah
        Map<String, String> rec = new LinkedHashMap<>();
        rec.put(jenis.kunci(), kunci);
        for (String k : kolom) {
            String v = isian.get(k);
            rec.put(k, v == null ? "" : v.trim());
        }

        String error = validasiUbah(jenis, rec);
        if (error != null)
            throw new ApiException(HttpStatus.BAD_REQUEST, error);

        // email tidak boleh dipakai akun lain (selain dirinya sendiri)
        if (jenis == JenisData.MAHASISWA || jenis == JenisData.DOSEN) {
            long dobel = hitungSql("SELECT COUNT(*) FROM " + jenis.tabel()
                    + " WHERE email = ? AND " + jenis.kunci() + " <> ?", rec.get("email"), kunci);
            if (dobel > 0) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "email " + rec.get("email") + " sudah dipakai akun lain.");
            }
        }

        String set = kolom.stream().map(k -> k + " = ?").collect(Collectors.joining(", "));
        List<Object> args = new ArrayList<>();
        for (String k : kolom)
            args.add(konversi(k, rec.get(k)));
        args.add(kunci);

        try {
            int n = jdbc.update("UPDATE " + jenis.tabel() + " SET " + set
                    + " WHERE " + jenis.kunci() + " = ?", args.toArray());
            if (n == 0)
                throw new ApiException(HttpStatus.NOT_FOUND, "data " + kunci + " nggak ditemukan.");
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "perubahan nggak bisa disimpan. cek lagi data yang dirujuk (mata kuliah, dosen, kelas).");
        }
    }

    private String validasiUbah(JenisData jenis, Map<String, String> r) {
        for (String k : kolomUbah(jenis)) {
            if (r.get(k).isEmpty())
                return "kolom " + k + " nggak boleh kosong.";
        }
        return switch (jenis) {
            case MAHASISWA, DOSEN -> cekDomainEmail(jenis, r.get("email"));
            case MATA_KULIAH -> {
                int sks = angka(r.get("sks"));
                yield (sks < 1 || sks > 9) ? "SKS " + r.get("sks") + " harus angka 1 sampai 9." : null;
            }
            case KELAS -> adaDi("dosen", "nid", r.get("nid")) ? null
                    : "NID " + r.get("nid") + " nggak ditemukan. impor dosen dulu.";
            default -> validasi(jenis, r); // jadwal: cek penuh seperti saat impor
        };
    }

    // IMPOR EXCEL

    /**
     * semua baris dicek dulu. kalau ada satu aja yang salah, nggak ada yang
     * disimpen.
     * baris yang udah ada (atau dobel di file) dilewati sebagai duplikat.
     */
    @Transactional
    public HasilImport impor(JenisData jenis, List<Map<String, String>> baris, String adminId) {
        // kunci yang udah ada di database, ditarik sekali aja biar nggak query tiap
        // baris
        Set<String> sudahAda = ambilKunciDb(jenis);
        // khusus mahasiswa: npm yang udah punya profil, biar mata kuliah tambahan nggak
        // bikin profil dobel
        Set<String> npmAda = new HashSet<>(jenis == JenisData.MAHASISWA
                ? jdbc.queryForList("SELECT npm FROM mahasiswa", String.class)
                : List.of());

        List<Perintah> rencana = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        int berhasil = 0;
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
            if (!sudahAda.add(kunciDari(jenis, rec))) {
                duplikat++;
                continue;
            }

            boolean profilAda = jenis == JenisData.MAHASISWA && !npmAda.add(rec.get("npm"));
            rencana.addAll(siapkan(jenis, rec, adminId, profilAda));
            berhasil++;
        }

        if (!errors.isEmpty()) {
            // return biasa (bukan throw) biar riwayat "Gagal" tetap kesimpen
            catatRiwayat(jenis, "Gagal", 0, duplikat);
            return new HasilImport(0, duplikat, errors);
        }

        try {
            for (Perintah p : rencana)
                jdbc.update(p.sql(), p.args());
        } catch (DataIntegrityViolationException e) {
            // throw bikin @Transactional rollback, jadi semua baris batal masuk
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "impor dibatalkan. ada data yang dirujuk belum ada (mata kuliah, dosen, atau kelas). cek urutan impornya.");
        }

        catatRiwayat(jenis, "Berhasil", berhasil, duplikat);
        return new HasilImport(berhasil, duplikat, List.of());
    }

    // PERINTAH SQL

    // ubah satu baris (yang udah lolos validasi) jadi daftar perintah SQL.
    // di sini id_admin dan password diisi otomatis, bukan dari excel.
    private List<Perintah> siapkan(JenisData jenis, Map<String, String> r, String adminId, boolean profilAda) {
        List<Perintah> hasil = new ArrayList<>();
        switch (jenis) {
            case MAHASISWA -> {
                if (!profilAda) {
                    // password awal = npm, id_admin = admin yang lagi login
                    hasil.add(new Perintah(
                            "INSERT INTO mahasiswa (npm, nama, email, password, id_admin) VALUES (?, ?, ?, ?, ?)",
                            new Object[] { r.get("npm"), r.get("nama"), r.get("email"), r.get("npm"), adminId }));
                }
                hasil.add(new Perintah("INSERT INTO mahasiswa_mk (npm, kode_mk) VALUES (?, ?)",
                        new Object[] { r.get("npm"), r.get("kode_mk") }));
            }
            case DOSEN -> hasil.add(new Perintah(
                    "INSERT INTO dosen (nid, nama, email, password, id_admin) VALUES (?, ?, ?, ?, ?)",
                    new Object[] { r.get("nid"), r.get("nama"), r.get("email"), r.get("nid"), adminId }));
            case MATA_KULIAH -> hasil.add(new Perintah(
                    "INSERT INTO mata_kuliah (kode_mk, nama_mk, sks) VALUES (?, ?, ?)",
                    new Object[] { r.get("kode_mk"), r.get("nama_mk"), Integer.parseInt(r.get("sks")) }));
            case KELAS -> hasil.add(new Perintah(
                    "INSERT INTO kelas (id_kelas, nama_kelas, semester, kode_mk, nid) VALUES (?, ?, ?, ?, ?)",
                    new Object[] { kunciDari(jenis, r), r.get("nama_kelas"), r.get("semester"), r.get("kode_mk"),
                            r.get("nid") }));
            case JADWAL_KULIAH -> hasil.add(new Perintah(
                    "INSERT INTO jadwal_kuliah (id_jadwal_kuliah, hari, ruangan, jam_mulai, jam_selesai, id_kelas) VALUES (?, ?, ?, ?, ?, ?)",
                    new Object[] { r.get("id_jadwal_kuliah"), r.get("hari"), r.get("ruangan"),
                            waktu(r.get("jam_mulai")), waktu(r.get("jam_selesai")), r.get("id_kelas") }));
            case JADWAL_UJIAN -> hasil.add(new Perintah(
                    "INSERT INTO jadwal_ujian (id_jadwal_ujian, jenis_ujian, tanggal_ujian, jam_mulai, jam_selesai, id_kelas) VALUES (?, ?, ?, ?, ?, ?)",
                    new Object[] { r.get("id_jadwal_ujian"), r.get("jenis_ujian"), tanggal(r.get("tanggal_ujian")),
                            waktu(r.get("jam_mulai")), waktu(r.get("jam_selesai")), r.get("id_kelas") }));
        }
        return hasil;
    }

    private boolean sudahAda(JenisData jenis, Map<String, String> r) {
        return switch (jenis) {
            case MAHASISWA -> hitungSql("SELECT COUNT(*) FROM mahasiswa_mk WHERE npm = ? AND kode_mk = ?",
                    r.get("npm"), r.get("kode_mk")) > 0;
            case KELAS -> adaDi("kelas", "id_kelas", kunciDari(jenis, r));
            default -> adaDi(jenis.tabel(), jenis.kunci(), r.get(jenis.kunci()));
        };
    }

    private Set<String> ambilKunciDb(JenisData jenis) {
        List<String> daftar = switch (jenis) {
            case MAHASISWA -> jdbc.queryForList("SELECT npm || '|' || kode_mk FROM mahasiswa_mk", String.class);
            case KELAS -> jdbc.queryForList("SELECT id_kelas FROM kelas", String.class);
            default -> jdbc.queryForList("SELECT " + jenis.kunci() + " FROM " + jenis.tabel(), String.class);
        };
        return new HashSet<>(daftar);
    }

    // kunci unik tiap baris. mahasiswa = npm|kode_mk, kelas = kode_mk-nama_kelas
    // (contoh AIF233101-A)
    private static String kunciDari(JenisData jenis, Map<String, String> r) {
        return switch (jenis) {
            case MAHASISWA -> r.get("npm") + "|" + r.get("kode_mk");
            case KELAS -> r.get("kode_mk") + "-" + r.get("nama_kelas");
            default -> r.get(jenis.kunci());
        };
    }

    private void catatRiwayat(JenisData jenis, String status, int berhasil, int duplikat) {
        jdbc.update("INSERT INTO riwayat_import (jenis, status, berhasil, duplikat) VALUES (?, ?, ?, ?)",
                jenis.label(), status, berhasil, duplikat);
    }

    // VALIDASI

    // cek satu baris. balikin pesan error, atau null kalau udah aman.
    private String validasi(JenisData jenis, Map<String, String> r) {
        for (String k : jenis.kolom()) {
            if (r.get(k).isEmpty())
                return "kolom " + k + " nggak boleh kosong.";
        }

        return switch (jenis) {
            case MAHASISWA -> {
                if (!r.get("npm").matches("\\d{10}"))
                    yield "NPM " + r.get("npm") + " harus 10 digit angka.";
                String emailError = cekDomainEmail(jenis, r.get("email"));
                if (emailError != null)
                    yield emailError;
                if (!adaDi("mata_kuliah", "kode_mk", r.get("kode_mk")))
                    yield "kode_mk " + r.get("kode_mk") + " nggak ditemukan. impor mata kuliah dulu.";
                yield null;
            }
            case DOSEN -> {
                if (!r.get("nid").matches("[A-Za-z0-9]+"))
                    yield "NID cuma boleh huruf dan angka.";
                String emailError = cekDomainEmail(jenis, r.get("email"));
                if (emailError != null)
                    yield emailError;
                yield null;
            }
            case MATA_KULIAH -> {
                int sks = angka(r.get("sks"));
                if (sks < 1 || sks > 9)
                    yield "SKS " + r.get("sks") + " harus angka 1 sampai 9.";
                yield null;
            }
            case KELAS -> {
                if (!r.get("nama_kelas").matches("[A-Z]"))
                    yield "nama kelas harus satu huruf kapital, contoh A atau B.";
                if (!adaDi("mata_kuliah", "kode_mk", r.get("kode_mk")))
                    yield "kode_mk " + r.get("kode_mk") + " nggak ditemukan. impor mata kuliah dulu.";
                if (!adaDi("dosen", "nid", r.get("nid")))
                    yield "NID " + r.get("nid") + " nggak ditemukan. impor dosen dulu.";
                yield null;
            }
            case JADWAL_KULIAH -> {
                if (!HARI.contains(r.get("hari")))
                    yield "hari " + r.get("hari") + " nggak valid.";
                if (!adaDi("kelas", "id_kelas", r.get("id_kelas")))
                    yield "ID_Kelas " + r.get("id_kelas") + " nggak ditemukan. impor kelas dulu.";
                yield cekJam(r.get("jam_mulai"), r.get("jam_selesai"));
            }
            case JADWAL_UJIAN -> {
                if (!JENIS_UJIAN.contains(r.get("jenis_ujian")))
                    yield "jenis ujian harus UTS atau UAS.";
                if (!tanggalValid(r.get("tanggal_ujian")))
                    yield "tanggal " + r.get("tanggal_ujian") + " harus format DD/MM/YYYY.";
                if (!adaDi("kelas", "id_kelas", r.get("id_kelas")))
                    yield "ID_Kelas " + r.get("id_kelas") + " nggak ditemukan. impor kelas dulu.";
                yield cekJam(r.get("jam_mulai"), r.get("jam_selesai"));
            }
        };
    }

    // email wajib pakai domain kampus. mahasiswa @student.unpar.ac.id, dosen
    // @unpar.ac.id
    private static String cekDomainEmail(JenisData jenis, String email) {
        String domain = jenis == JenisData.MAHASISWA ? "@student.unpar.ac.id" : "@unpar.ac.id";
        if (!isEmail(email) || !email.toLowerCase().endsWith(domain)) {
            return "email " + email + " harus pakai domain " + domain + ".";
        }
        return null;
    }

    private String cekJam(String mulai, String selesai) {
        if (!jamValid(mulai) || !jamValid(selesai))
            return "jam harus format HH:MM, contoh 07:00.";
        if (!LocalTime.parse(selesai, JAM).isAfter(LocalTime.parse(mulai, JAM)))
            return "jam selesai harus lebih besar dari jam mulai.";
        return null;
    }

    // HELPER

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

    private boolean adaDi(String tabel, String kolom, String nilai) {
        return hitungSql("SELECT COUNT(*) FROM " + tabel + " WHERE " + kolom + " = ?", nilai) > 0;
    }

    private long hitungSql(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    // ubah nilai dari browser ke tipe yang sesuai di database
    private static Object konversi(String kolom, String nilai) {
        return switch (kolom) {
            case "tanggal_ujian" -> tanggal(nilai);
            case "jam_mulai", "jam_selesai" -> waktu(nilai);
            case "sks" -> Integer.parseInt(nilai);
            default -> nilai;
        };
    }

    private static Time waktu(String v) {
        return Time.valueOf(LocalTime.parse(v, JAM));
    }

    private static Date tanggal(String v) {
        return Date.valueOf(LocalDate.parse(v, TANGGAL));
    }

    private static boolean isEmail(String v) {
        return v.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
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