package com.example.japres.auth;

import com.example.japres.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * pengujian white-box buat SessionUser.
 * cabang yang diuji:
 * - dari(): session null vs ada, atribut null vs ada
 * - wajib(): belum login (401), role beda (403), role cocok (balik user)
 *
 * ./gradlew test --tests "com.example.japres.auth.SessionUserTest"
 */
class SessionUserTest {

    @Test // session belum pernah dibuat -> null
    void dari_tanpaSession_null() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        assertNull(SessionUser.dari(req));
    }

    @Test // session ada tapi atribut user belum diset -> null
    void dari_sessionTanpaUser_null() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.getSession(true); // bikin session tapi ga naruh atribut
        assertNull(SessionUser.dari(req));
    }

    @Test // session ada dan ada usernya -> balik user
    void dari_adaUser_balikUser() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        SessionUser u = new SessionUser("ADM001", "admin", "Admin", "admin@unpar.ac.id");
        req.getSession(true).setAttribute(SessionUser.KEY, u);
        assertSame(u, SessionUser.dari(req));
    }

    @Test // wajib tapi belum login -> 401
    void wajib_belumLogin_401() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        ApiException e = assertThrows(ApiException.class, () -> SessionUser.wajib(req, "admin"));
        assertEquals(401, e.getStatus().value());
        assertEquals("Sesi berakhir. Silakan login kembali.", e.getMessage());
    }

    @Test // login tapi role beda -> 403
    void wajib_roleBeda_403() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.getSession(true).setAttribute(SessionUser.KEY, new SessionUser("NID1", "dosen", "D", "d@unpar.ac.id"));
        ApiException e = assertThrows(ApiException.class, () -> SessionUser.wajib(req, "admin"));
        assertEquals(403, e.getStatus().value());
        assertEquals("Anda tidak memiliki akses ke halaman ini.", e.getMessage());
    }

    @Test // role cocok -> balik user
    void wajib_roleCocok_balikUser() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        SessionUser u = new SessionUser("ADM001", "admin", "Admin", "admin@unpar.ac.id");
        req.getSession(true).setAttribute(SessionUser.KEY, u);
        assertSame(u, SessionUser.wajib(req, "admin"));
    }
}