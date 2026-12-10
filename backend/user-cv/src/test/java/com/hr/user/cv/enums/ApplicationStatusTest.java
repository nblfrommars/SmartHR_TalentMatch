package com.hr.user.cv.enums;

import static com.hr.user.cv.enums.ApplicationStatus.*;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ApplicationStatusTest {

    @Test
    void hrChiDiTheoThuTuHopLe() {
        assertTrue(APPLIED.hrCanMoveTo(REVIEWING));
        assertTrue(APPLIED.hrCanMoveTo(REJECTED));
        assertTrue(SHORTLISTED.hrCanMoveTo(HIRED));
        assertFalse(APPLIED.hrCanMoveTo(HIRED));
        assertFalse(REJECTED.hrCanMoveTo(REVIEWING));
        assertFalse(WITHDRAWN.hrCanMoveTo(REVIEWING));
        assertFalse(APPLIED.hrCanMoveTo(WITHDRAWN));
        assertFalse(APPLIED.hrCanMoveTo(JOB_REMOVED));
    }

    @Test
    void rutDonVaKetThuc() {
        assertTrue(SHORTLISTED.withdrawable());
        assertFalse(HIRED.withdrawable());
        assertTrue(JOB_REMOVED.terminal());
        assertFalse(REVIEWING.terminal());
    }
}
