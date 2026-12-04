package com.studentmanagement.sms_api.service;

import com.studentmanagement.sms_api.dto.request.StudentRequestDto;
import com.studentmanagement.sms_api.dto.response.ImportPreviewResponseDto;
import com.studentmanagement.sms_api.dto.response.ImportResultResponseDto;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

public interface StudentImportService {
    ImportPreviewResponseDto preview(MultipartFile file, LocalDate enrollmentDate);
    ImportResultResponseDto confirm(List<StudentRequestDto> students);
}
