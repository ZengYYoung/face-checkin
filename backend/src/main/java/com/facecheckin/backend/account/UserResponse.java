package com.facecheckin.backend.account;

public record UserResponse(String id, String studentNo, String name, String role, boolean hasFacePhoto) {
    public boolean administrator() {
        return "ADMIN".equals(role);
    }
}
