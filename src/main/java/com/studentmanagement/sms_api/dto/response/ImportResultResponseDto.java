package com.studentmanagement.sms_api.dto.response;

import lombok.Data;

import java.util.List;

@Data
public class ImportResultResponseDto {
    private int createdCount;
    private List<ImportRowDto> failedRows;
}