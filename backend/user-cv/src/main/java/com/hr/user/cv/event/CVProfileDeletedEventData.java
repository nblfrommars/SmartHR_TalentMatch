package com.hr.user.cv.event;

import java.util.UUID;

/** Dữ liệu của cv_profile.deleted: chỉ cần biết CV của ai (cvId = userId). */
public record CVProfileDeletedEventData(UUID userId) {
}
