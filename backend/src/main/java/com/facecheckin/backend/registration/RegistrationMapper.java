package com.facecheckin.backend.registration;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
interface RegistrationMapper {

    @Select("SELECT EXISTS(SELECT 1 FROM users WHERE student_no = #{studentNo})")
    boolean studentExists(String studentNo);

    @Insert("""
            INSERT INTO users (id, student_no, name, password_hash, role)
            VALUES (#{id}, #{studentNo}, #{name}, #{passwordHash}, 'STUDENT')
            """)
    void insertStudent(@Param("id") String id, @Param("studentNo") String studentNo,
            @Param("name") String name, @Param("passwordHash") String passwordHash);

    @Insert("""
            INSERT INTO face_photos (user_id, face_id, photo_path)
            VALUES (#{userId}, #{faceId}, #{photoPath})
            """)
    void insertPhoto(@Param("userId") String userId, @Param("faceId") String faceId,
            @Param("photoPath") String photoPath);
}
