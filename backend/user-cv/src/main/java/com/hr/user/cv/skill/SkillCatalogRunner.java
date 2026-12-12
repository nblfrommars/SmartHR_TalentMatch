package com.hr.user.cv.skill;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Đồng bộ danh mục kỹ năng mỗi lần khởi động (đổi file danh mục thì chỉ cần deploy lại). */
@Component
@RequiredArgsConstructor
@Slf4j
public class SkillCatalogRunner implements ApplicationRunner {

    private final SkillCatalogSync sync;

    @Override
    public void run(ApplicationArguments args) {
        SkillCatalogSync.Result result = sync.sync();
        log.info("Danh mục kỹ năng: {} kỹ năng chuẩn, thêm mới {}, gộp {} kỹ năng trùng",
                result.catalogSize(), result.created(), result.merged());
    }
}
