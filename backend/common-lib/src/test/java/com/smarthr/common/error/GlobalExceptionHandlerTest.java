package com.smarthr.common.error;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.resource.NoResourceFoundException;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void routeKhongTonTaiTra404() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/skills");
        var res = handler.handleUnexpected(new NoResourceFoundException(HttpMethod.GET, "api/v1/skills"), req);
        assertEquals(404, res.getStatusCode().value());
        assertEquals(404, res.getBody().status());
    }

    @Test
    void viPhamRangBuocDuLieuTra409KhongLoSql() {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/cvs");
        var res = handler.handleDataIntegrity(new org.springframework.dao.DataIntegrityViolationException(
                "value too long for type character varying(255)"), req);
        assertEquals(409, res.getStatusCode().value());
        assertEquals("The data conflicts with existing data or violates a constraint", res.getBody().message());
    }

    @Test
    void loiKhongBietVanLa500() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/x");
        var res = handler.handleUnexpected(new IllegalStateException("boom"), req);
        assertEquals(500, res.getStatusCode().value());
        assertEquals("Internal server error", res.getBody().message());
    }

    @Test
    void nhanDienTheoTenLopCaLopCon() {
        assertEquals(HttpStatus.FORBIDDEN, GlobalExceptionHandler.mapByClassName(
                new org.springframework.security.access.AccessDeniedException("no")));
        assertEquals(HttpStatus.FORBIDDEN, GlobalExceptionHandler.mapByClassName(new SubDenied()));
        assertNull(GlobalExceptionHandler.mapByClassName(new RuntimeException()));
    }

    /** Lớp con của AccessDeniedException cũng phải ra 403. */
    static class SubDenied extends org.springframework.security.access.AccessDeniedException {
        SubDenied() {
            super("sub");
        }
    }
}
