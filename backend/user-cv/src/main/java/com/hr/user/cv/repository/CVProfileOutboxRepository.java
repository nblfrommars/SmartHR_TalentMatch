package com.hr.user.cv.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.hr.user.cv.entity.CVProfileOutbox;

public interface CVProfileOutboxRepository extends JpaRepository<CVProfileOutbox, UUID> {

    /**
     * Khóa các event chưa gửi. SKIP LOCKED: chạy nhiều instance thì mỗi instance lấy một phần khác nhau,
     * không gửi trùng event.
     */
    @Query(value = """
            SELECT * FROM cv_profile_outbox
            WHERE published = false
            ORDER BY created_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<CVProfileOutbox> lockUnpublished(@Param("limit") int limit);

    @Modifying
    @Query("DELETE FROM CVProfileOutbox o WHERE o.published = true AND o.createdAt < :before")
    int deletePublishedBefore(@Param("before") OffsetDateTime before);
}
