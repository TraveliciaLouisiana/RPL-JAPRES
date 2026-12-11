package com.example.japres.admin;

import com.example.japres.admin.AdminModels.HasilImport;
import com.example.japres.admin.AdminModels.Ringkasan;
import com.example.japres.admin.AdminModels.ImportRequest;
import com.example.japres.auth.SessionUser;
import com.example.japres.common.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * pengujian white-box buat AdminController.
 * fokus ke cabang yang ada di controller: cek hak akses admin dan validasi body
 * impor.
 * service di belakangnya pakai FakeJdbc jadi ga perlu database beneran.
 *
 * ./gradlew test --tests "com.example.japres.admin.AdminControllerTest"
 */
class AdminControllerTest {

    private FakeJdbc db;
    private AdminController controller;

    @BeforeEach
    void siapkan() {
        db = new FakeJdbc()
                .ada("mata_kuliah.kode_mk", "AIF233101")
                .ada("dosen.nid", "NID001")
                .ada("kelas.id_kelas", "AIF233101-A");
        controller = new AdminController(new AdminService(db));
    }

    private static MockHttpServletRequest reqAdmin() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.getSession(true).setAttribute(SessionUser.KEY,
                new SessionUser("ADM001", "admin", "Admin", "admin@unpar.ac.id"));
        return req;
    }

    private static MockHttpServletRequest reqTanpaLogin() {
        return new MockHttpServletRequest();
    }

    private static MockHttpServletRequest reqDosen() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.getSession(true).setAttribute(SessionUser.KEY,
                new SessionUser("NID001", "dosen", "Dosen", "dosen@unpar.ac.id"));
        return req;
    }

    private static Map<String, String> baris(String... kv) {
        java.util.LinkedHashMap<String, String> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2)
            m.put(kv[i], kv[i + 1]);
        return m;
    }

    // akses

    @Test // belum login -> 401
    void ringkasan_belumLogin_401() {
        ApiException e = assertThrows(ApiException.class, () -> controller.ringkasan(reqTanpaLogin()));
        assertEquals(401, e.getStatus().value());
        assertEquals("Sesi berakhir. Silakan login kembali.", e.getMessage());
    }

    @Test // login tapi bukan admin -> 403
    void ringkasan_bukanAdmin_403() {
        ApiException e = assertThrows(ApiException.class, () -> controller.ringkasan(reqDosen()));
        assertEquals(403, e.getStatus().value());
        assertEquals("Anda tidak memiliki akses ke halaman ini.", e.getMessage());
    }

    @Test // admin boleh akses ringkasan (delegasi ke service)
    void ringkasan_admin_ok() {
        Ringkasan r = controller.ringkasan(reqAdmin());
        assertEquals(0, r.mahasiswa());
        assertEquals(0, r.dosen());
        assertEquals(0, r.mataKuliah());
        assertEquals(0, r.dataJadwal());
    }

    @Test // hapus tanpa login juga ditolak
    void hapus_belumLogin_401() {
        ApiException e = assertThrows(ApiException.class, () -> controller.hapus("dosen", "NID001", reqTanpaLogin()));
        assertEquals(401, e.getStatus().value());
    }

    @Test // hapus dengan role salah ditolak
    void hapus_bukanAdmin_403() {
        ApiException e = assertThrows(ApiException.class, () -> controller.hapus("dosen", "NID001", reqDosen()));
        assertEquals(403, e.getStatus().value());
    }

    // impor: cabang body

    @Test // body null -> 400
    void impor_bodyNull_400() {
        ApiException e = assertThrows(ApiException.class, () -> controller.impor("dosen", null, reqAdmin()));
        assertEquals(400, e.getStatus().value());
        assertEquals("file nggak berisi data.", e.getMessage());
    }

    @Test // rows null -> 400
    void impor_rowsNull_400() {
        ApiException e = assertThrows(ApiException.class,
                () -> controller.impor("dosen", new ImportRequest(null), reqAdmin()));
        assertEquals(400, e.getStatus().value());
        assertEquals("file nggak berisi data.", e.getMessage());
    }

    @Test // rows kosong -> 400
    void impor_rowsKosong_400() {
        ApiException e = assertThrows(ApiException.class,
                () -> controller.impor("dosen", new ImportRequest(List.of()), reqAdmin()));
        assertEquals(400, e.getStatus().value());
        assertEquals("file nggak berisi data.", e.getMessage());
    }

    @Test // body valid -> diteruskan ke service dan balik hasil
    void impor_valid_diteruskanKeService() {
        ImportRequest body = new ImportRequest(List.of(
                baris("nid", "NID101", "nama", "Dosen A", "email", "a@unpar.ac.id")));
        HasilImport h = controller.impor("dosen", body, reqAdmin());
        assertEquals(1, h.berhasil());
        assertEquals(0, h.duplikat());
        assertTrue(h.errors().isEmpty());
    }

    @Test // jenis tidak dikenal -> 404 (dari JenisData.dari)
    void daftar_jenisTidakDikenal_404() {
        ApiException e = assertThrows(ApiException.class, () -> controller.daftar("ngawur", reqAdmin()));
        assertEquals(404, e.getStatus().value());
    }

    // tambah / hapus delegasi

    @Test // tambah lewat controller: admin valid, data tersimpan
    void tambah_valid_201() {
        var resp = controller.tambah("dosen",
                baris("nid", "NID777", "nama", "Andi", "email", "andi@unpar.ac.id"),
                reqAdmin());
        assertEquals(201, resp.getStatusCode().value());
        assertEquals(1, db.insertKe("dosen").size());
    }

    @Test // hapus lewat controller: data ada, balikin 204
    void hapus_valid_204() {
        var resp = controller.hapus("dosen", "NID001", reqAdmin());
        assertEquals(204, resp.getStatusCode().value());
    }
}