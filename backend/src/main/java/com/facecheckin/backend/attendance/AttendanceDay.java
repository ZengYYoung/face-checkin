package com.facecheckin.backend.attendance;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

record AttendanceDay(LocalDate date, OffsetDateTime firstCheckInAt, OffsetDateTime lastCheckOutAt, String status) {

    static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    static AttendanceDay of(LocalDate date, LocalDateTime first, LocalDateTime last) {
        return new AttendanceDay(date, timestamp(first), last == null ? null : timestamp(last),
                last == null ? "PENDING_CHECKOUT" : "COMPLETE");
    }

    static OffsetDateTime timestamp(LocalDateTime value) {
        return value.atZone(ZONE).toOffsetDateTime();
    }
}
