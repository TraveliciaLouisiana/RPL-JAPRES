package com.example.japres.admin;

import com.example.japres.admin.AdminModels.HasilImport;
import com.example.japres.admin.AdminModels.ImportRequest;
import com.example.japres.admin.AdminModels.Ringkasan;
import com.example.japres.admin.AdminModels.Riwayat;
import com.example.japres.auth.SessionUser;
import com.example.japres.common.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * semua endpoint halaman admin. setiap method ngecek dulu: harus login sebagai
 * admin.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService service;

    public AdminController(AdminService service) {
        this.service = service;
    }

    // belum login -> 401, login tapi bukan admin -> 403 (diatur di SessionUser)
    private static void wajibAdmin(HttpServletRequest request) {
        SessionUser.wajib(request, "admin");
    }

    // id admin yang lagi login, dipakai buat ngisi id_admin di data yang dibikin
    private static String adminId(HttpServletRequest request) {
        return SessionUser.wajib(request, "admin").id();
    }

    @GetMapping("/ringkasan")
    public Ringkasan ringkasan(HttpServletRequest request) {
        wajibAdmin(request);
        return service.ringkasan();
    }

    @GetMapping("/riwayat-import")
    public List<Riwayat> riwayat(HttpServletRequest request) {
        wajibAdmin(request);
        return service.riwayat();
    }

    // GET /api/admin/mahasiswa, /api/admin/kelas, dst
    @GetMapping("/{jenis}")
    public List<Map<String, Object>> daftar(@PathVariable("jenis") String jenis, HttpServletRequest request) {
        wajibAdmin(request);
        return service.semua(JenisData.dari(jenis));
    }

    @PostMapping("/{jenis}")
    public ResponseEntity<Void> tambah(@PathVariable("jenis") String jenis,
            @RequestBody Map<String, String> isian,
            HttpServletRequest request) {
        service.tambah(JenisData.dari(jenis), isian, adminId(request));
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PutMapping("/{jenis}/{kunci}")
    public ResponseEntity<Void> ubah(@PathVariable("jenis") String jenis,
            @PathVariable("kunci") String kunci,
            @RequestBody Map<String, String> isian,
            HttpServletRequest request) {
        wajibAdmin(request);
        service.ubah(JenisData.dari(jenis), kunci, isian);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{jenis}/{kunci}")
    public ResponseEntity<Void> hapus(@PathVariable("jenis") String jenis,
            @PathVariable("kunci") String kunci,
            HttpServletRequest request) {
        wajibAdmin(request);
        service.hapus(JenisData.dari(jenis), kunci);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{jenis}/impor")
    public HasilImport impor(@PathVariable("jenis") String jenis,
            @RequestBody ImportRequest body,
            HttpServletRequest request) {
        String adminId = adminId(request);
        if (body == null || body.rows() == null || body.rows().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "file nggak berisi data.");
        }
        return service.impor(JenisData.dari(jenis), body.rows(), adminId);
    }
}