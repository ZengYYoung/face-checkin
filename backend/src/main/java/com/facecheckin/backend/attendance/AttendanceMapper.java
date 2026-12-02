package com.facecheckin.backend.attendance;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
interface AttendanceMapper {

    String FILTER = """
            FROM checkins c JOIN users u ON u.id = c.user_id
            WHERE c.attendance_date BETWEEN #{from} AND #{to}
              AND (#{userId} IS NULL OR u.id = #{userId})
              AND (#{studentNo} IS NULL OR u.student_no = #{studentNo})
            """;

    @Select("SELECT COUNT(DISTINCT c.user_id, c.attendance_date) " + FILTER)
    long count(LocalDate from, LocalDate to, String userId, String studentNo);

    @Select("""
            SELECT u.id, u.student_no, u.name, c.attendance_date, MIN(c.received_at) AS first_at,
                CASE WHEN COUNT(*) > 1 THEN MAX(c.received_at) ELSE NULL END AS last_at
            """ + FILTER + """
            GROUP BY c.attendance_date, u.id, u.student_no, u.name
            ORDER BY c.attendance_date DESC, u.student_no
            LIMIT #{size} OFFSET #{offset}
            """)
    List<DailyAttendance> list(LocalDate from, LocalDate to, String userId, String studentNo, int size, long offset);

    record DailyAttendance(String userId, String studentNo, String name, LocalDate date,
                           LocalDateTime firstAt, LocalDateTime lastAt) {
        Result response() {
            var day = AttendanceDay.of(date, firstAt, lastAt);
            return new Result(userId, studentNo, name, date, day.firstCheckInAt(), day.lastCheckOutAt(), day.status());
        }
    }

    record Result(String userId, String studentNo, String name, LocalDate date,
                  OffsetDateTime firstCheckInAt, OffsetDateTime lastCheckOutAt, String status) {}
}
