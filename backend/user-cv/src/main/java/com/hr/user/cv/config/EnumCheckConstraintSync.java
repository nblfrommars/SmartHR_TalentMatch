package com.hr.user.cv.config;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.hr.user.cv.enums.ApplicationStatus;
import com.hr.user.cv.enums.InvitationStatus;

/**
 * Đồng bộ CHECK constraint của các cột enum với code.
 *
 * user-cv đang dùng {@code ddl-auto: update}: Hibernate tạo constraint {@code <bảng>_<cột>_check} lúc tạo bảng
 * lần đầu nhưng KHÔNG cập nhật khi enum có thêm giá trị. DB tạo trước khi có {@code JOB_REMOVED} vì vậy từ chối
 * ghi trạng thái này: xóa job thì consumer user-cv lỗi, đơn kẹt ở APPLIED (FLOW-01 trong rà soát).
 * Chạy sau khi Hibernate dựng schema, trước khi Kafka listener bắt đầu nhận message.
 * Khi chuyển user-cv sang Flyway thì thay bằng migration.
 */
@Component
public class EnumCheckConstraintSync implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(EnumCheckConstraintSync.class);

    record EnumColumn(String table, String column, Class<? extends Enum<?>> type) {
    }

    static final List<EnumColumn> COLUMNS = List.of(
            new EnumColumn("job_application", "status", ApplicationStatus.class),
            new EnumColumn("job_invitation", "status", InvitationStatus.class));

    private final JdbcTemplate jdbc;
    private final DataSource dataSource;

    public EnumCheckConstraintSync(JdbcTemplate jdbc, DataSource dataSource) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (!isPostgres()) {
            return;
        }
        for (EnumColumn column : COLUMNS) {
            Boolean exists = jdbc.queryForObject("select to_regclass(?) is not null", Boolean.class, column.table());
            if (!Boolean.TRUE.equals(exists)) {
                continue;
            }
            String name = column.table() + "_" + column.column() + "_check";
            jdbc.execute("alter table " + column.table() + " drop constraint if exists " + name);
            jdbc.execute("alter table " + column.table() + " add constraint " + name + " check ("
                    + column.column() + " in (" + values(column.type()) + "))");
        }
        log.info("Đã đồng bộ CHECK constraint của {} cột enum", COLUMNS.size());
    }

    static String values(Class<? extends Enum<?>> type) {
        return Arrays.stream(type.getEnumConstants())
                .map(value -> "'" + value.name() + "'")
                .collect(Collectors.joining(","));
    }

    private boolean isPostgres() {
        try (Connection connection = dataSource.getConnection()) {
            return "PostgreSQL".equalsIgnoreCase(connection.getMetaData().getDatabaseProductName());
        } catch (SQLException ex) {
            log.warn("Không xác định được loại database, bỏ qua đồng bộ constraint: {}", ex.getMessage());
            return false;
        }
    }
}
