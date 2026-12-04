package com.example.japres.dosen;

import com.example.japres.auth.SessionUser;
import com.example.japres.dosen.AturModels.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Endpoint halaman "Kelas & Pengawas". NID selalu dari sesi login, bukan dari parameter. */
@RestController
@RequestMapping("/api/dosen/atur")
public class AturController {

    private final AturService service;

    public AturController(AturService service) {
        this.service = service;
    }

    @GetMapping
    public DataAtur data(HttpServletRequest request) {
        return service.data(SessionUser.wajib(request, "dosen").id());
    }

    /** {"sudahKonfirmasi": true}. Dipanggil saat login dan oleh penjaga halaman dosen. */
    @GetMapping("/status")
    public Map<String, Boolean> status(HttpServletRequest request) {
        return Map.of("sudahKonfirmasi", service.status(SessionUser.wajib(request, "dosen").id()));
    }

    /** Form konfirmasi pertama: hanya KELAS. Hanya bisa dilakukan sekali per semester. {"kelas": ["AIF233101-A"]} -> 204 */
    @PutMapping("/kelas")
    public ResponseEntity<Void> simpanKelas(@RequestBody SimpanKelasRequest body, HttpServletRequest request) {
        service.simpanKelas(SessionUser.wajib(request, "dosen").id(), body.kelas());
        return ResponseEntity.noContent().build();
    }

    /** {"awas": ["AIF233401-UTS"]} -> 204 */
    @PutMapping("/awas")
    public ResponseEntity<Void> simpanAwas(@RequestBody SimpanAwasRequest body, HttpServletRequest request) {
        service.simpanAwas(SessionUser.wajib(request, "dosen").id(), body.awas());
        return ResponseEntity.noContent().build();
    }
}