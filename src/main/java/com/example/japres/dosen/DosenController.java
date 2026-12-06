package com.example.japres.dosen;

import com.example.japres.auth.SessionUser;
import com.example.japres.common.ApiException;
import com.example.japres.dosen.DosenModels.*;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Semua endpoint halaman dosen. NID selalu diambil dari sesi login (bukan dari parameter),
 * dan setiap aksi pada tugas besar dicek dulu: hanya dosen pengampu yang boleh.
 */
@RestController
@RequestMapping("/api/dosen")
public class DosenController {

    private final DosenService service;

    public DosenController(DosenService service) {
        this.service = service;
    }

    public record TambahKelompokRequest(String idTugasBesar) {}

    public record KunciRequest(boolean dikunci) {}

    private static String nid(HttpServletRequest request) {
        return SessionUser.wajib(request, "dosen").id();
    }

    @GetMapping("/profil")
    public Profil profil(HttpServletRequest request) {
        return service.profil(nid(request));
    }

    @GetMapping("/mata-kuliah")
    public List<MataKuliah> mataKuliah(HttpServletRequest request) {
        return service.mataKuliah(nid(request));
    }

    @GetMapping("/kelompok")
    public DataKelompok kelompok(@RequestParam("tb") String idTugasBesar,
                                 @RequestParam(value = "kelas", required = false) String kelas,
                                 HttpServletRequest request) {
        return service.kelompok(nid(request), idTugasBesar, kelas);
    }

    /** Tombol "Tambah Kelompok": {"idTugasBesar": "TB01"} -> 201 {"id": "KLP-RPL-05"} */
    @PostMapping("/kelompok")
    public ResponseEntity<Map<String, String>> tambahKelompok(@RequestBody TambahKelompokRequest body,
                                                              HttpServletRequest request) {
        String id = service.tambahKelompok(nid(request), body.idTugasBesar());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", id));
    }

    /**
     * Data kalender satu minggu. tanggal = tanggal mana pun di minggu itu (default: hari ini);
     * kelompok = kelompok yang dipilih (opsional) untuk menghitung waktu bentrok anggotanya.
     */
    @GetMapping("/jadwal")
    public DataJadwal jadwal(@RequestParam("tb") String idTugasBesar,
                             @RequestParam(value = "kelompok", required = false) String idKelompok,
                             @RequestParam(value = "tanggal", required = false) String tanggal,
                             HttpServletRequest request) {
        LocalDate acuan;
        try {
            acuan = tanggal == null || tanggal.isBlank() ? LocalDate.now() : LocalDate.parse(tanggal);
        } catch (RuntimeException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Format tanggal tidak valid.");
        }
        return service.jadwal(nid(request), idTugasBesar, idKelompok, acuan);
    }

    public record SimpanPresentasiRequest(String tanggal, String mulai, String ruangan) {}

    /** "Tetapkan Jadwal Presentasi" / "Edit Slot": {"tanggal": "2026-12-09", "mulai": "10:00", "ruangan": "9018"} */
    @PutMapping("/kelompok/{id}/presentasi")
    public JadwalPresentasi simpanPresentasi(@PathVariable("id") String idKelompok,
                                             @RequestBody SimpanPresentasiRequest body, HttpServletRequest request) {
        if (body == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Data jadwal wajib diisi.");
        }
        return service.simpanPresentasi(nid(request), idKelompok, body.tanggal(), body.mulai(), body.ruangan());
    }

    /** "Remove Slot" */
    @DeleteMapping("/kelompok/{id}/presentasi")
    public ResponseEntity<Void> hapusPresentasi(@PathVariable("id") String idKelompok, HttpServletRequest request) {
        service.hapusPresentasi(nid(request), idKelompok);
        return ResponseEntity.noContent().build();
    }

    /** Kunci / buka kunci kelompok: {"dikunci": true} */
    @PutMapping("/tugas-besar/{id}/kunci")
    public ResponseEntity<Void> kunci(@PathVariable("id") String idTugasBesar, @RequestBody KunciRequest body,
                                      HttpServletRequest request) {
        service.aturKunci(nid(request), idTugasBesar, body.dikunci());
        return ResponseEntity.noContent().build();
    }

    public record KuotaRequest(Integer kuota) {}

    /** Ubah kuota anggota per kelompok: {"kuota": 4}. Tidak boleh kurang dari kelompok terbesar. */
    @PutMapping("/tugas-besar/{id}/kuota")
    public ResponseEntity<Void> kuota(@PathVariable("id") String idTugasBesar, @RequestBody KuotaRequest body,
                                      HttpServletRequest request) {
        if (body == null || body.kuota() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Kuota wajib diisi.");
        }
        service.aturKuota(nid(request), idTugasBesar, body.kuota());
        return ResponseEntity.noContent().build();
    }

    /** Mahasiswa yang mengambil mata kuliah ini, beserta kelompoknya (untuk "Tambah Anggota"). */
    @GetMapping("/peserta")
    public List<Peserta> peserta(@RequestParam("tb") String idTugasBesar, HttpServletRequest request) {
        return service.peserta(nid(request), idTugasBesar);
    }

    /** Hapus kelompok beserta keanggotaan dan jadwal presentasinya (hanya sebelum dikunci). */
    @DeleteMapping("/kelompok/{id}")
    public ResponseEntity<Void> hapusKelompok(@PathVariable("id") String idKelompok, HttpServletRequest request) {
        service.hapusKelompok(nid(request), idKelompok);
        return ResponseEntity.noContent().build();
    }

    /** Masukkan mahasiswa ke kelompok, atau pindahkan dari kelompok lain (hanya sebelum dikunci, kuota dicek). */
    @PutMapping("/kelompok/{id}/anggota/{npm}")
    public ResponseEntity<Void> masukkanAnggota(@PathVariable("id") String idKelompok, @PathVariable("npm") String npm,
                                                HttpServletRequest request) {
        service.masukkanAnggota(nid(request), idKelompok, npm);
        return ResponseEntity.noContent().build();
    }

    /** Keluarkan mahasiswa dari kelompok (hanya sebelum dikunci). */
    @DeleteMapping("/kelompok/{id}/anggota/{npm}")
    public ResponseEntity<Void> keluarkanAnggota(@PathVariable("id") String idKelompok, @PathVariable("npm") String npm,
                                                 HttpServletRequest request) {
        service.keluarkanAnggota(nid(request), idKelompok, npm);
        return ResponseEntity.noContent().build();
    }

    /** "Hapus Semua Jadwal": hapus jadwal presentasi semua kelompok tugas besar ini -> 200 {"dihapus": 4} */
    @DeleteMapping("/tugas-besar/{id}/presentasi")
    public Map<String, Integer> hapusSemuaPresentasi(@PathVariable("id") String idTugasBesar, HttpServletRequest request) {
        return Map.of("dihapus", service.hapusSemuaPresentasi(nid(request), idTugasBesar));
    }

    public record DurasiRequest(Integer durasi) {}

    /** Ubah durasi presentasi (menit, sama untuk semua kelompok): {"durasi": 40}. Ditolak bila sudah ada jadwal presentasi. */
    @PutMapping("/tugas-besar/{id}/durasi")
    public ResponseEntity<Void> durasi(@PathVariable("id") String idTugasBesar, @RequestBody DurasiRequest body,
                                       HttpServletRequest request) {
        if (body == null || body.durasi() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Durasi presentasi wajib diisi.");
        }
        service.aturDurasi(nid(request), idTugasBesar, body.durasi());
        return ResponseEntity.noContent().build();
    }
}