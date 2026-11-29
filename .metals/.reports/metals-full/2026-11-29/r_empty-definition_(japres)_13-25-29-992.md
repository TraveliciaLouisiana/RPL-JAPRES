file:///D:/Data/Life/UNPAR/SEM%207/RPL/RPL-JAPRES/src/main/java/com/example/japres/portal/PortalController.java
empty definition using pc, found symbol in pc: 
semanticdb not found
empty definition using fallback
non-local guesses:

offset: 1491
uri: file:///D:/Data/Life/UNPAR/SEM%207/RPL/RPL-JAPRES/src/main/java/com/example/japres/portal/PortalController.java
text:
```scala
package com.example.japres.portal;

import com.example.japres.auth.SessionUser;
import com.example.japres.portal.PortalModels.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * Semua endpoint halaman mahasiswa. NPM selalu diambil dari sesi login (bukan dari parameter),
 * jadi mahasiswa tidak bisa melihat / mengubah data mahasiswa lain.
 *
 * Perubahan konsep kelompok:
 *  - Endpoint "buat kelompok" (POST /kelompok) DIHAPUS: kelompok dibuat oleh Dosen.
 *  - Endpoint "gabung" diganti "simpan" (PUT): memilih kelompok lalu menekan tombol Simpan (sekaligus bisa pindah).
 */
@RestController
@RequestMapping("/api/portal")
public class PortalController {

    private final PortalService service;

    public PortalController(PortalService service) {
        this.service = service;
    }

<<<<<<< HEAD@@
    public record BuatKelompokRequest(String kodeMk) {}

    // bentuk JSON yang dikirim form: {"idKelas": ["AIF233101-A", "AIF233201-B", ...]}
    public record SimpanFrsRequest(List<String> idKelas) {}

=======
>>>>>>> origin/springboot
    private static String npm(HttpServletRequest request) {
        return SessionUser.wajib(request, "mahasiswa").id();
    }

    @GetMapping("/profil")
    public Profil profil(HttpServletRequest request) {
        return service.profil(npm(request));
    }

    @GetMapping("/frs/status")
    public Map<String, Boolean> statusFrs(HttpServletRequest request) {
        return Map.of("sudahIsi", service.sudahIsiFrs(npm(request)));
    }

    @GetMapping("/frs/pilihan")
    public List<MataKuliahPilihan> pilihanFrs(HttpServletRequest request) {
        npm(request);
        return service.pilihanFrs();
    }

    // menerima daftar kelas pilihan mahasiswa, lalu menyimpannya ke database
    @PostMapping("/frs")
    public ResponseEntity<Void> simpanFrs(@RequestBody SimpanFrsRequest body, HttpServletRequest request) {
        // npm(request) = NPM dari sesi login, jadi mahasiswa tidak bisa menyimpan FRS atas nama orang lain
        service.simpanFrs(npm(request), body.idKelas());
        // 204 = berhasil, tidak ada isi yang dikembalikan
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/mata-kuliah")
    public List<MataKuliah> mataKuliah(HttpServletRequest request) {
        return service.mataKuliah(npm(request));
    }

    @GetMapping("/jadwal-kuliah")
    public List<JadwalKuliah> jadwalKuliah(HttpServletRequest request) {
        return service.jadwalKuliah(npm(request));
    }

    @GetMapping("/kelompok")
    public DataKelompok kelompok(@RequestParam("kode") String kode, HttpServletRequest request) {
        return service.kelompok(npm(request), kode);
    }

    /** Tombol "Simpan": masuk (atau pindah) ke kelompok {id}. */
    @PutMapping("/kelompok/{id}/simpan")
    public ResponseEntity<Void> simpan(@PathVariable("id") String id, HttpServletRequest request) {
        service.simpan(npm(request), id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/kelompok/{id}/anggota-saya")
    public ResponseEntity<Void> keluar(@PathVariable("id") String id, HttpServletRequest request) {
        service.keluar(npm(request), id);
        return ResponseEntity.noContent().build();
    }
}

```


#### Short summary: 

empty definition using pc, found symbol in pc: 