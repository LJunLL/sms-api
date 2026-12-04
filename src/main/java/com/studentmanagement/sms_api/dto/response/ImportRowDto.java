package com.studentmanagement.sms_api.dto.response;

import com.studentmanagement.sms_api.dto.request.StudentRequestDto;
import com.studentmanagement.sms_api.dto.response.enums.ImportRowStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ImportRowDto {
    private int rowNumber;
    private StudentRequestDto data;
    private List<String> errors;
    private ImportRowStatus status;
}
