package com.facecheckin.backend.attendance;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface CheckInMapper {

    @Insert("""
            INSERT INTO check_in_requests (request_id, photo_digest) VALUES (#{requestId}, #{photoDigest})
            ON DUPLICATE KEY UPDATE request_id = check_in_requests.request_id
            """)
    void bindRequest(String requestId, byte[] photoDigest);

    @Select("""
            SELECT photo_digest, attempt_token, COALESCE(lease_until > UTC_TIMESTAMP(6), FALSE) AS in_progress
            FROM check_in_requests WHERE request_id = #{requestId} FOR UPDATE
            """)
    Request lockRequest(String requestId);

    @Update("""
            UPDATE check_in_requests SET attempt_token = #{token}, lease_until = DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 60 SECOND)
            WHERE request_id = #{requestId}
            """)
    void claim(String requestId, String token);

    @Update("""
            UPDATE check_in_requests SET attempt_token = NULL, lease_until = NULL
            WHERE request_id = #{requestId} AND attempt_token = #{token}
            """)
    void release(String requestId, String token);

    @Select("""
            SELECT id, masked_name, received_at, attendance_date, snapshot_first_at, snapshot_last_at
            FROM checkins WHERE request_id = #{requestId}
            """)
    Snapshot findSnapshot(String requestId);

    @Select("""
            <script>
            SELECT face_id, user_id FROM face_photos WHERE face_id IN
            <foreach collection="faceIds" item="faceId" open="(" separator="," close=")">#{faceId}</foreach>
            </script>
            """)
    List<ActiveFace> findActiveFaces(Collection<String> faceIds);

    @Select("SELECT name FROM users WHERE id = #{userId} FOR UPDATE")
    String lockUser(String userId);

    @Select("SELECT face_id FROM face_photos WHERE user_id = #{userId}")
    String currentFace(String userId);

    @Select("""
            SELECT MIN(received_at) AS first_at, MAX(received_at) AS last_at
            FROM checkins WHERE user_id = #{userId} AND attendance_date = #{date}
            """)
    DailyTimes dailyTimes(String userId, LocalDate date);

    @Insert("""
            INSERT INTO checkins (id, request_id, user_id, attendance_date, received_at,
                masked_name, snapshot_first_at, snapshot_last_at)
            VALUES (#{snapshot.id}, #{requestId}, #{userId}, #{snapshot.attendanceDate}, #{snapshot.receivedAt},
                #{snapshot.maskedName}, #{snapshot.snapshotFirstAt}, #{snapshot.snapshotLastAt})
            """)
    void insert(String requestId, String userId, Snapshot snapshot);

    record Request(byte[] photoDigest, String attemptToken, boolean inProgress) {}

    record Snapshot(String id, String maskedName, LocalDateTime receivedAt, LocalDate attendanceDate,
                    LocalDateTime snapshotFirstAt, LocalDateTime snapshotLastAt) {
        CheckInResult response() {
            return new CheckInResult(id, maskedName, AttendanceDay.timestamp(receivedAt),
                    AttendanceDay.of(attendanceDate, snapshotFirstAt, snapshotLastAt));
        }
    }

    record ActiveFace(String faceId, String userId) {}

    record DailyTimes(LocalDateTime firstAt, LocalDateTime lastAt) {}
}
