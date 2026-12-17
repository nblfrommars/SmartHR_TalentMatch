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

    @Test
    void validationErrorReturns400WithFieldDetails() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/jobs");
        org.springframework.validation.BeanPropertyBindingResult binding =
                new org.springframework.validation.BeanPropertyBindingResult(new Object(), "jobReq");
        binding.addError(new org.springframework.validation.FieldError("jobReq", "title", "must not be blank"));
        binding.addError(new org.springframework.validation.ObjectError("jobReq", "invalid range"));
        org.springframework.core.MethodParameter param = new org.springframework.core.MethodParameter(
                GlobalExceptionHandlerTest.class.getDeclaredMethod("dummyMethod", String.class), 0);

        var res = handler.handleValidation(
                new org.springframework.web.bind.MethodArgumentNotValidException(param, binding), req);

        assertEquals(400, res.getStatusCode().value());
        assertEquals("Validation failed", res.getBody().message());
        assertEquals(2, res.getBody().details().size());
        assertEquals("title", res.getBody().details().get(0).field());
        assertEquals("jobReq", res.getBody().details().get(1).field());
    }

    @Test
    void maxUploadSizeReturns413() {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/attachments");
        var res = handler.handleBadRequest(new org.springframework.web.multipart.MaxUploadSizeExceededException(5_000_000), req);
        assertEquals(413, res.getStatusCode().value());
        assertEquals("File size must not exceed 5 MB", res.getBody().message());
    }

    @Test
    void badRequestExceptionsReturn400() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/jobs");
        var res = handler.handleBadRequest(
                new org.springframework.web.bind.MissingServletRequestParameterException("page", "int"), req);
        assertEquals(400, res.getStatusCode().value());
        assertEquals("/api/v1/jobs", res.getBody().path());
    }

    @Test
    void optimisticLockReturns409() {
        MockHttpServletRequest req = new MockHttpServletRequest("PUT", "/api/v1/jobs/1");
        var res = handler.handleOptimisticLock(
                new org.springframework.dao.OptimisticLockingFailureException("stale"), req);
        assertEquals(409, res.getStatusCode().value());
        assertEquals("The resource was modified concurrently, please retry", res.getBody().message());
    }

    @Test
    void responseStatusExceptionPreservesStatusAndReason() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/jobs/1");
        var res = handler.handleStatus(
                new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"), req);
        assertEquals(404, res.getStatusCode().value());
        assertEquals("Job not found", res.getBody().message());
    }

    @Test
    void authenticationAndAccessDeniedMapTo401And403() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/admin");
        var unauth = handler.handleUnexpected(
                new org.springframework.security.authentication.BadCredentialsException("bad"), req);
        assertEquals(401, unauth.getStatusCode().value());
        assertEquals("Authentication required", unauth.getBody().message());

        var forbidden = handler.handleUnexpected(
                new org.springframework.security.access.AccessDeniedException("internal reason"), req);
        assertEquals(403, forbidden.getStatusCode().value());
        assertEquals("Access denied", forbidden.getBody().message());
    }

    @SuppressWarnings("unused")
    private static void dummyMethod(String arg) {
    }
}
