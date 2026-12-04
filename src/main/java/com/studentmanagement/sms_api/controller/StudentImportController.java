package com.studentmanagement.sms_api.controller;

import com.studentmanagement.sms_api.dto.request.StudentRequestDto;
import com.studentmanagement.sms_api.dto.response.ImportPreviewResponseDto;
import com.studentmanagement.sms_api.dto.response.ImportResultResponseDto;
import com.studentmanagement.sms_api.service.StudentImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/students/import")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ROLE_ADMIN')")
public class StudentImportController {

    private final StudentImportService studentImportService;

    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportPreviewResponseDto> preview(
            @RequestParam("file") MultipartFile file,
            @RequestParam("enrollmentDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate enrollmentDate) {
        return ResponseEntity.ok(studentImportService.preview(file, enrollmentDate));
    }

    @PostMapping("/confirm")
    public ResponseEntity<ImportResultResponseDto> confirm(@RequestBody List<StudentRequestDto> studentRequestDto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(studentImportService.confirm(studentRequestDto));
    }
}
