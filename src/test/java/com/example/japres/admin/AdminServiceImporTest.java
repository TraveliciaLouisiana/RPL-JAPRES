package com.example.japres.admin;

import com.example.japres.admin.AdminModels.HasilImport;
import com.example.japres.common.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pengujian WHITE-BOX untuk AdminService.impor (impor Excel, FR-4.1.x). Tanpa Spring / PostgreSQL (FakeJdbc).
 *   ./gradlew test --tests "com.example.japres.admin.AdminServiceImporTest"
 *
 * Keputusan di impor():
 *   I1  jenis == MAHASISWA? (saat menyiapkan daftar NPM yang sudah punya profil)
 *   I2  for: masih ada baris?
 *   I3  baris kosong semua? (dilewati)
 *   I4  ada error validasi?
 *   I5  kunci sudah ada (di database atau sebelumnya di file)? -> duplikat
 *   I6  jenis == MAHASISWA? (profilAda, kondisi pertama)
 *   I7  NPM sudah punya profil? (profilAda, kondisi kedua)
 *   I8  ada error di salah satu baris? -> semua batal, riwayat "Gagal"
 *   I9  for: masih ada perintah SQL untuk dijalankan?
 *   I10 DataIntegrityViolation saat menyimpan? -> 400
 *   V(G) = 10 + 1 = 11 jalur independen -> IP1..IP11 di bawah.
 *
 * Batasan: rollback @Transactional (semua baris batal bila satu gagal disimpan) tidak aktif tanpa Spring;
 * di sini dibuktikan ApiException dilempar dan riwayat tidak dicatat. Rollback-nya diuji black-box.
 */
class AdminServiceImporTest {

    private FakeJdbc db;
    private AdminService service;

    @BeforeEach
    void siapkan() {
        db = new FakeJdbc()
                .ada("mata_kuliah.kode_mk", "AIF233101", "AIF233201")
                .ada("dosen.nid", "NID001");
        service = new AdminService(db);
    }

    private static Map<String, String> baris(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return m;
    }

    private static Map<String, String> dosen(String nid, String email) {
        return baris("nid", nid, "nama", "Dosen " + nid, "email", email);
    }

    private static Map<String, String> mhs(String npm, String kodeMk) {
        return baris("npm", npm, "nama", "Mhs " + npm, "email", npm + "@student.unpar.ac.id", "kode_mk", kodeMk);
    }

    /** Argumen INSERT riwayat_import terakhir: [jenis, status, berhasil, duplikat] */
    private Object[] riwayat() {
        List<Object[]> r = db.insertKe("riwayat_import");
        return r.get(r.size() - 1);
    }

    @Test // IP1: I1 salah, I2 salah (file tanpa baris) -> berhasil 0, riwayat tetap "Berhasil"
    void impor_tanpaBaris_berhasilNol() {
        HasilImport h = service.impor(JenisData.DOSEN, List.of(), "ADM001");
        assertEquals(new HasilImport(0, 0, List.of()), h);
        assertEquals("Berhasil", riwayat()[1]);
    }

    @Test // IP2: semua baris valid -> semuanya disimpan, riwayat "Berhasil" dengan jumlahnya
    void impor_semuaValid_disimpan() {
        HasilImport h = service.impor(JenisData.DOSEN,
                List.of(dosen("NID101", "a@unpar.ac.id"), dosen("NID102", "b@unpar.ac.id")), "ADM001");
        assertEquals(new HasilImport(2, 0, List.of()), h);
        assertEquals(2, db.insertKe("dosen").size());
        assertEquals(List.of("Data Dosen", "Berhasil", 2, 0), List.of(riwayat()));
    }

    @Test // IP3: I1 salah -> impor bukan mahasiswa tidak mengambil daftar NPM sama sekali
    void impor_bukanMahasiswa_tidakMembacaDaftarNpm() {
        service.impor(JenisData.DOSEN, List.of(dosen("NID101", "a@unpar.ac.id")), "ADM001");
        assertTrue(db.sqlDaftar.stream().noneMatch(s -> s.equals("SELECT npm FROM mahasiswa")));
    }

    @Test // IP4: I3 benar -> baris kosong (spasi saja) dilewati, tidak dihitung berhasil/duplikat/error
    void impor_barisKosong_dilewati() {
        HasilImport h = service.impor(JenisData.DOSEN,
                List.of(dosen("NID101", "a@unpar.ac.id"), baris("nid", " ", "nama", "", "email", "")), "ADM001");
        assertEquals(new HasilImport(1, 0, List.of()), h);
    }

    @Test // IP5: I4 benar, I8 benar -> satu baris salah: TIDAK ADA yang disimpan, riwayat "Gagal",
          //      nomor baris = indeks + 2 (baris 1 Excel adalah header)
    void impor_adaBarisSalah_semuaBatal() {
        HasilImport h = service.impor(JenisData.DOSEN,
                List.of(dosen("NID101", "a@unpar.ac.id"), dosen("NID102", "bukan-email")), "ADM001");
        assertEquals(new HasilImport(0, 0, List.of("baris 3: email bukan-email harus pakai domain @unpar.ac.id.")), h);
        assertEquals(0, db.insertKe("dosen").size());
        assertEquals(List.of("Data Dosen", "Gagal", 0, 0), List.of(riwayat()));
    }

    @Test // IP6: I5 benar -> kunci sudah ada di database: dihitung duplikat, dilewati
    void impor_duplikatDiDatabase_dilewati() {
        HasilImport h = service.impor(JenisData.DOSEN,
                List.of(dosen("NID001", "lama@unpar.ac.id"), dosen("NID101", "a@unpar.ac.id")), "ADM001");
        assertEquals(new HasilImport(1, 1, List.of()), h);
        assertEquals(1, db.insertKe("dosen").size());
    }

    @Test // IP7: I5 benar untuk baris kedua -> kunci dobel di dalam file yang sama
    void impor_duplikatDalamFile_dilewati() {
        HasilImport h = service.impor(JenisData.DOSEN,
                List.of(dosen("NID101", "a@unpar.ac.id"), dosen("NID101", "a2@unpar.ac.id")), "ADM001");
        assertEquals(new HasilImport(1, 1, List.of()), h);
    }

    @Test // IP8: I6 benar, I7 salah -> mahasiswa baru: profil + mata kuliah
    void impor_mahasiswaBaru_profilDanMataKuliah() {
        service.impor(JenisData.MAHASISWA, List.of(mhs("6182401901", "AIF233101")), "ADM001");
        assertEquals(1, db.insertKe("mahasiswa").size());
        assertEquals(1, db.insertKe("mahasiswa_mk").size());
    }

    @Test // IP9: I7 benar -> NPM yang sama dua kali di file (beda mata kuliah): profil hanya sekali
    void impor_npmSamaBedaMataKuliah_profilSekali() {
        HasilImport h = service.impor(JenisData.MAHASISWA,
                List.of(mhs("6182401901", "AIF233101"), mhs("6182401901", "AIF233201")), "ADM001");
        assertEquals(new HasilImport(2, 0, List.of()), h);
        assertEquals(1, db.insertKe("mahasiswa").size());
        assertEquals(2, db.insertKe("mahasiswa_mk").size());
    }

    @Test // IP10: I7 benar karena NPM sudah ada di database -> hanya mata kuliah yang ditambahkan
    void impor_npmSudahAdaDiDatabase_hanyaMataKuliah() {
        db.ada("mahasiswa.npm", "6182401101");
        service.impor(JenisData.MAHASISWA, List.of(mhs("6182401101", "AIF233201")), "ADM001");
        assertEquals(0, db.insertKe("mahasiswa").size());
        assertEquals(1, db.insertKe("mahasiswa_mk").size());
    }

    @Test // IP11: I10 benar -> gagal menyimpan (foreign key) = 400, riwayat TIDAK dicatat
    void impor_pelanggaranForeignKey_400() {
        db.gagalJika("INSERT INTO dosen");
        ApiException e = assertThrows(ApiException.class, () ->
                service.impor(JenisData.DOSEN, List.of(dosen("NID101", "a@unpar.ac.id")), "ADM999"));
        assertEquals(400, e.getStatus().value());
        assertEquals("impor dibatalkan. ada data yang dirujuk belum ada (mata kuliah, dosen, atau kelas). cek urutan impornya.",
                e.getMessage());
        assertEquals(0, db.insertKe("riwayat_import").size());
    }
}
