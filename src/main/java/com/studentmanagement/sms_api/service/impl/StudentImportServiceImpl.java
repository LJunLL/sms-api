package com.studentmanagement.sms_api.service.impl;

import com.studentmanagement.sms_api.ai.ExtractedStudentDto;
import com.studentmanagement.sms_api.ai.StudentAiExtractor;
import com.studentmanagement.sms_api.dto.request.StudentRequestDto;
import com.studentmanagement.sms_api.dto.response.ImportPreviewResponseDto;
import com.studentmanagement.sms_api.dto.response.ImportResultResponseDto;
import com.studentmanagement.sms_api.dto.response.ImportRowDto;
import com.studentmanagement.sms_api.dto.response.enums.ImportRowStatus;
import com.studentmanagement.sms_api.exception.AiDisabledException;
import com.studentmanagement.sms_api.exception.DuplicateResourceException;
import com.studentmanagement.sms_api.exception.InvalidFileException;
import com.studentmanagement.sms_api.repository.StudentRepository;
import com.studentmanagement.sms_api.service.StudentImportService;
import com.studentmanagement.sms_api.service.StudentService;
import jakarta.validation.ConstraintViolation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import jakarta.validation.Validator;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class StudentImportServiceImpl implements StudentImportService {

    private final Optional<StudentAiExtractor> aiExtractor;
    private final Validator validator;
    private final StudentRepository studentRepository;
    private final StudentService studentService;

    @Value("${app.import.max-rows:50}")
    private int maxRows;

    @Override
    public ImportPreviewResponseDto preview(MultipartFile file, LocalDate enrollmentDate) {
        if (aiExtractor.isEmpty()) {
            throw new AiDisabledException("AI import is disabled in this environment");
        }

        String content = readFileContent(file);
        List<ExtractedStudentDto> students = aiExtractor.get().extract(content);
        if (students.size() > maxRows) {
            throw new InvalidFileException("The file exceeds the maximum of " + maxRows + " students");
        }

        List<ImportRowDto> importRowDtoList = new ArrayList<>();
        Set<String> dniSeen = new HashSet<>();
        Set<String> emailSeen = new HashSet<>();
        int countValid = 0, countDuplicate = 0, countInvalid = 0;

        for (int i = 0; i < students.size(); i++) {
            List<String> errors = new ArrayList<>();
            ExtractedStudentDto extracted = students.get(i);
            if(extracted == null){
                continue;
            }
            StudentRequestDto student = toRequest(extracted, enrollmentDate, errors);
            String dni = student.getDni();
            String email = student.getEmail();
            boolean isDuplicate = false;

            if (dni != null) {
                if (studentRepository.existsByDni(dni)) {
                    isDuplicate = true;
                    errors.add("dni | Already exists");
                } else if (dniSeen.contains(dni)) {
                    isDuplicate = true;
                    errors.add("dni | Repeated in the file");
                }
                dniSeen.add(dni);
            }

            if(email != null) {
                String emailKey = email.toLowerCase();
                if(studentRepository.existsByEmailIgnoreCase(emailKey)) {
                    isDuplicate = true;
                    errors.add("email | Already exists");
                }else if(emailSeen.contains(emailKey)) {
                    isDuplicate = true;
                    errors.add("email | Repeated in the file");
                }
                emailSeen.add(emailKey);
            }

            errors.addAll(validationErrors(student));

            ImportRowStatus status;
            if (isDuplicate) {
                status = ImportRowStatus.DUPLICATE;
                countDuplicate++;
            } else if (!errors.isEmpty()) {
                status = ImportRowStatus.INVALID;
                countInvalid++;
            } else {
                status = ImportRowStatus.VALID;
                countValid++;
            }

            ImportRowDto row = buildRow(i + 1, student, errors, status);
            importRowDtoList.add(row);
        }

        ImportPreviewResponseDto preview = new ImportPreviewResponseDto();
        preview.setRows(importRowDtoList);
        preview.setValidCount(countValid);
        preview.setInvalidCount(countInvalid);
        preview.setDuplicateCount(countDuplicate);
        return preview;
    }

    @Override
    public ImportResultResponseDto confirm(List<StudentRequestDto> students) {
        List<ImportRowDto> failedRows = new ArrayList<>();
        int createdCount = 0;

        for(int i = 0; i < students.size(); i++) {
            StudentRequestDto s = students.get(i);

            if(s == null){
                failedRows.add(buildRow(i + 1, s, List.of("This row is empty"), ImportRowStatus.INVALID));
                continue;
            }

            List<String> errors = validationErrors(s);

            if(!errors.isEmpty()) {
                failedRows.add(buildRow(i+1, s, errors, ImportRowStatus.INVALID));
                continue;
            }

            try{
              studentService.create(s);
              createdCount++;
            }catch(DuplicateResourceException e ){
                failedRows.add(buildRow(i + 1, s, List.of(e.getMessage()), ImportRowStatus.DUPLICATE));
            }catch(RuntimeException e ){
                log.error("Unexpected error importing row {}", i + 1, e);
                failedRows.add(buildRow(i+1, s, List.of("Could not save this student"), ImportRowStatus.INVALID));
            }
        }

        ImportResultResponseDto result = new ImportResultResponseDto();
        result.setCreatedCount(createdCount);
        result.setFailedRows(failedRows);
        return result;
    }

    private String readFileContent(MultipartFile file) {
        if(file.isEmpty()) {
            throw new InvalidFileException("The file is empty");
        }

        String fileName = file.getOriginalFilename();
        if(fileName == null) {
            throw new InvalidFileException("The file has no name");
        }

        String lower = fileName.toLowerCase();
        if(!lower.endsWith(".csv") && !lower.endsWith(".txt")) {
            throw new InvalidFileException("Only .csv and .txt files are allowed");
        }

        StringBuilder content = new StringBuilder();
        int rowCount = 0;

        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), decoder))) {
            String line;
            while((line = reader.readLine()) != null){
                if(line.contains("\0")) {
                    throw new InvalidFileException("The file is not a valid text file");
                }
                rowCount++;
                if(rowCount > maxRows + 1) {
                    throw new InvalidFileException("The file has exceeded the maximum number of rows");
                }
                content.append(line).append("\n");
            }
        }catch(CharacterCodingException e){
            throw new InvalidFileException("The file is not a valid text file");
        }catch(IOException e){
            throw new UncheckedIOException("Could not read the uploaded file", e);
        }
        if(content.toString().isBlank()) {
            throw new InvalidFileException("The file has no data");
        }
        return content.toString();
    }

    private List<String> validationErrors(StudentRequestDto student) {
        List<String> errors = new ArrayList<>();
        for (ConstraintViolation<StudentRequestDto> violation : validator.validate(student)) {
            errors.add(violation.getPropertyPath() + " | " + violation.getMessage());
        }
        return errors;
    }

    private ImportRowDto buildRow(int rowNumber, StudentRequestDto student,
                                  List<String> errors, ImportRowStatus status) {
        ImportRowDto row = new ImportRowDto();
        row.setRowNumber(rowNumber);
        row.setData(student);
        row.setErrors(errors);
        row.setStatus(status);
        return row;
    }

    private StudentRequestDto toRequest(ExtractedStudentDto extracted, LocalDate defaultEnrollmentDate, List<String> errors) {
            StudentRequestDto student = new StudentRequestDto();
            student.setDni(extracted.dni());
            student.setName(extracted.name());
            student.setLastName(extracted.lastName());
            student.setEmail(extracted.email());
            student.setPhone(extracted.phone());
            student.setBirthday(parseDate(extracted.birthday(), "birthday", errors));
            LocalDate enrollmentDate = parseDate(extracted.enrollmentDate(), "enrollmentDate", errors);
            student.setEnrollmentDate(enrollmentDate != null ? enrollmentDate : defaultEnrollmentDate);
            return student;
    }

    private LocalDate parseDate(String text, String field, List<String> errors) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            errors.add(field + " | Invalid date: " + text);
            return null;
        }
    }
}