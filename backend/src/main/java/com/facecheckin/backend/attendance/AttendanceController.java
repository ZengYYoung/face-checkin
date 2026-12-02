package com.facecheckin.backend.attendance;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import com.facecheckin.backend.account.SessionService;
import com.facecheckin.backend.api.ApiException;
import com.facecheckin.backend.api.PageRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AttendanceController {

    private final SessionService sessions;
    private final AttendanceMapper attendance;

    AttendanceController(SessionService sessions, AttendanceMapper attendance) {
        this.sessions = sessions;
        this.attendance = attendance;
    }

    @GetMapping("/api/v1/attendance-days")
    @Transactional(readOnly = true)
    ResponseEntity<PageRequest.Result<AttendanceMapper.Result>> list(
            @RequestParam(required = false) String from, @RequestParam(required = false) String to,
            @RequestParam(required = false) String studentNo, @RequestParam(required = false) String page,
            @RequestParam(required = false) String size, HttpServletRequest request) {
        var viewer = sessions.requireUser(request);
        if (!viewer.administrator() && studentNo != null) {
            throw ApiException.forbidden("只有管理员可以按学号筛选考勤。");
        }
        PageRequest.validateStudentNo(studentNo);
        var paging = PageRequest.parse(page, size);

        LocalDate today = LocalDate.now(AttendanceDay.ZONE);
        LocalDate start = from != null ? date(from, "from") : to != null ? date(to, "to") : today;
        LocalDate end = to == null ? start : date(to, "to");
        if (start.isAfter(end)) {
            throw ApiException.invalid("from", "开始日期不能晚于结束日期。");
        }
        String userId = viewer.administrator() ? null : viewer.id();
        long total = attendance.count(start, end, userId, studentNo);
        var items = attendance.list(start, end, userId, studentNo, paging.size(), paging.offset()).stream()
                .map(AttendanceMapper.DailyAttendance::response).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(paging.result(items, total));
    }

    private static LocalDate date(String value, String field) {
        try {
            if (value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                return LocalDate.parse(value);
            }
        } catch (DateTimeParseException ignored) {
            // Invalid dates use the same field error as an invalid format.
        }
        throw ApiException.invalid(field, "请输入有效日期，格式为 YYYY-MM-DD。");
    }
}
