package com.hr.user.cv.config;

import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.hr.user.cv.entity.Position;
import com.hr.user.cv.repository.PositionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * DB mới thì danh mục vị trí trống, ô "Vị trí mong muốn" ở form CV không có gì để chọn.
 * Chỉ thêm khi bảng còn trống, ADMIN vẫn sửa / thêm được qua /api/v1/positions.
 * (Địa điểm dùng danh mục của job-service: GET /api/v1/jobs/locations.)
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ReferenceDataSeeder implements ApplicationRunner {

    static final List<String[]> DEFAULT_POSITIONS = List.of(
            new String[] {"INTERN", "Thực tập sinh"},
            new String[] {"FRESHER", "Fresher"},
            new String[] {"JUNIOR", "Junior"},
            new String[] {"MIDDLE", "Middle"},
            new String[] {"SENIOR", "Senior"},
            new String[] {"LEAD", "Trưởng nhóm"},
            new String[] {"MANAGER", "Quản lý"});

    private final PositionRepository positionRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (positionRepository.count() > 0) {
            return;
        }
        for (String[] item : DEFAULT_POSITIONS) {
            Position position = new Position();
            position.setCode(item[0]);
            position.setName(item[1]);
            position.setActive(true);
            positionRepository.save(position);
        }
        log.info("Đã tạo {} vị trí mặc định", DEFAULT_POSITIONS.size());
    }
}
