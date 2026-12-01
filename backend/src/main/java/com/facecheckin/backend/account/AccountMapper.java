package com.facecheckin.backend.account;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
interface AccountMapper {

    String SELECT_ACCOUNT = """
            SELECT u.id, u.student_no, u.name, u.role, p.photo_path
            FROM users u LEFT JOIN face_photos p ON p.user_id = u.id
            """;

    @Select("SELECT id, password_hash FROM users WHERE student_no = #{studentNo}")
    Credentials findCredentials(String studentNo);

    @Select(SELECT_ACCOUNT + " WHERE u.id = #{id}")
    Account findAccount(String id);

    record Credentials(String id, String passwordHash) {}

    record Account(String id, String studentNo, String name, String role, String photoPath) {
        UserResponse toResponse() {
            return new UserResponse(id, studentNo, name, role, photoPath != null);
        }
    }
}
