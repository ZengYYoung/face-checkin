package com.facecheckin.backend.face;

import java.util.List;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface PhotoMapper {

    @Select("SELECT id FROM users WHERE id = #{userId} FOR UPDATE")
    String lockUser(String userId);

    @Select("SELECT face_id, photo_path FROM face_photos WHERE user_id = #{userId}")
    Mapping find(String userId);

    @Insert("""
            INSERT INTO face_photos (user_id, face_id, photo_path)
            VALUES (#{userId}, #{faceId}, #{photoPath})
            """)
    void insert(String userId, String faceId, String photoPath);

    @Update("""
            UPDATE face_photos SET face_id = #{faceId}, photo_path = #{photoPath}
            WHERE user_id = #{userId}
            """)
    void update(String userId, String faceId, String photoPath);

    @Delete("DELETE FROM face_photos WHERE user_id = #{userId}")
    void delete(String userId);

    @Insert("""
            INSERT INTO photo_cleanup (id, photo_path, retry_at)
            VALUES (#{id}, #{photoPath}, DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 10 MINUTE))
            """)
    void trackUpload(String id, String photoPath);

    @Update("""
            UPDATE photo_cleanup
            SET retry_at = LEAST(retry_at, DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 30 SECOND))
            WHERE id = #{id} AND NOT claimed
            """)
    void expedite(String id);

    @Delete("DELETE FROM photo_cleanup WHERE id = #{id} AND NOT claimed")
    int activate(String id);

    @Insert("""
            INSERT INTO photo_cleanup (id, photo_path, face_id, retry_at)
            VALUES (#{id}, #{photoPath}, #{faceId}, UTC_TIMESTAMP(6))
            """)
    void retire(String id, String photoPath, String faceId);

    @Select("""
            SELECT id, photo_path, face_id FROM photo_cleanup WHERE retry_at <= UTC_TIMESTAMP(6)
            ORDER BY retry_at LIMIT 10
            """)
    List<Cleanup> due();

    @Update("""
            UPDATE photo_cleanup SET claimed = TRUE, retry_at = DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 2 MINUTE)
            WHERE id = #{id} AND retry_at <= UTC_TIMESTAMP(6)
            """)
    int claim(String id);

    @Delete("DELETE FROM photo_cleanup WHERE id = #{id}")
    void clear(String id);

    record Mapping(String faceId, String photoPath) {}

    record Cleanup(String id, String photoPath, String faceId) {}
}
