package com.facecheckin.backend.attendance;

import java.time.OffsetDateTime;

record CheckInResult(String checkInId, String maskedName, OffsetDateTime receivedAt, AttendanceDay day) {}
