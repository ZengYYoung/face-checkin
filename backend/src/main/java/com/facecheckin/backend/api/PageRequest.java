package com.facecheckin.backend.api;

import java.util.List;

public record PageRequest(int page, int size) {

    public static PageRequest parse(String page, String size) {
        return new PageRequest(number(page, "page", 1, Integer.MAX_VALUE), number(size, "size", 20, 100));
    }

    public static void validateStudentNo(String studentNo) {
        if (studentNo != null && !studentNo.matches("[0-9]{1,32}")) {
            throw ApiException.invalid("studentNo", "请输入 1 至 32 位数字学号。");
        }
    }

    public long offset() {
        return (long) (page - 1) * size;
    }

    public <T> Result<T> result(List<T> items, long total) {
        return new Result<>(items, page, size, total);
    }

    private static int number(String value, String field, int defaultValue, int maximum) {
        if (value == null) {
            return defaultValue;
        }
        try {
            int number = Integer.parseInt(value);
            if (number >= 1 && number <= maximum && value.matches("[0-9]+")) {
                return number;
            }
        } catch (NumberFormatException ignored) {
            // Unparseable and out-of-range values use the same field error.
        }
        throw ApiException.invalid(field, "分页参数超出允许范围。");
    }

    public record Result<T>(List<T> items, int page, int size, long total) {}
}
