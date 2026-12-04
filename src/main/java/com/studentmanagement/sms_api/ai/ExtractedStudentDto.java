package com.studentmanagement.sms_api.ai;

public record ExtractedStudentDto(
        String dni, String name, String lastName, String email,
        String phone, String birthday, String enrollmentDate) {}
