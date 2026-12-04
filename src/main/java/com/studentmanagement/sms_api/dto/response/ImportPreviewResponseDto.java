package com.studentmanagement.sms_api.dto.response;

import lombok.Data;

import java.util.List;

@Data
public class ImportPreviewResponseDto {
    private List<ImportRowDto> rows;
    private int validCount;
    private int invalidCount;
    private int duplicateCount;
}