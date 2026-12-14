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
import com.studentmanagement.sms_api.service.StudentService;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.util.*;

@ExtendWith(MockitoExtension.class)
class StudentImportServiceImplTest {

    @Mock
    private StudentAiExtractor aiExtractor;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private StudentService studentService;


    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
    private StudentImportServiceImpl service;
    private static final LocalDate ENROLLMENT_DATE = LocalDate.of(2026, 9, 15);

    @BeforeEach
    void setUp() {
        service = new StudentImportServiceImpl(
                Optional.of(aiExtractor), validator, studentRepository, studentService);
        ReflectionTestUtils.setField(service, "maxRows", 50);
    }

    @Test
    void preview_throwsAiDisabledException_whenAiIsDisabled() {
        // Arrange
        StudentImportServiceImpl disabledService = new StudentImportServiceImpl(
                Optional.empty(), validator, studentRepository, studentService);

        // Act & Assert
        assertThrows(AiDisabledException.class,
                () -> disabledService.preview(csvFile("dni;name"), ENROLLMENT_DATE));
        verifyNoInteractions(studentRepository, studentService);
    }

    @Test
    void preview_throwsInvalidFileException_whenFileHasInvalidFormat() {
        // Arrange
        MockMultipartFile file = new MockMultipartFile(
                "file", "photo.png", "image/png", "dni;name".getBytes(StandardCharsets.UTF_8));

        // Act & Assert
        assertThrows(InvalidFileException.class,
                () -> service.preview(file, ENROLLMENT_DATE));
        verifyNoInteractions(aiExtractor, studentRepository, studentService);
    }

    @Test
    void preview_throwsInvalidFileException_whenFileIsEmpty(){
        // Arrange
        MockMultipartFile file = csvFile("");

        // Act & Assert
        InvalidFileException ex = assertThrows(InvalidFileException.class,
                () -> service.preview(file, ENROLLMENT_DATE));
        assertEquals("The file is empty", ex.getMessage());
        verifyNoInteractions(aiExtractor, studentRepository, studentService);
    }

    @Test
    void preview_throwsInvalidFileException_whenFileIsBlank(){
        // Arrange
        MockMultipartFile file = csvFile(" \n\n\n");

        // Act & Assert
        InvalidFileException ex = assertThrows(InvalidFileException.class,
                () -> service.preview(file, ENROLLMENT_DATE));
        assertEquals("The file has no data", ex.getMessage());
        verifyNoInteractions(aiExtractor, studentRepository, studentService);
    }

    @Test
    void preview_marksRowAsDuplicate_whenDniAlreadyExists(){
        // Arrange
        ExtractedStudentDto extracted = new ExtractedStudentDto(
                "11223344B", "Lucía", "Pérez Gómez", "lucia@mail.com",
                "611222333", "2005-02-14", null);

        when(aiExtractor.extract(anyString())).thenReturn(List.of(extracted));
        when(studentRepository.existsByDni("11223344B")).thenReturn(true);

        // Act
        ImportPreviewResponseDto result = service.preview(csvFile("student;dni\nLucía;11223344B"), ENROLLMENT_DATE);
        ImportRowDto row = result.getRows().getFirst();

        // Assert
        assertEquals(ImportRowStatus.DUPLICATE, row.getStatus());
        assertTrue(row.getErrors().contains("dni | Already exists"));
        assertEquals(1, result.getDuplicateCount());
        assertEquals(0, result.getValidCount());
    }

    @Test
    void preview_marksRowAsDuplicate_whenEmailAlreadyExists(){
        // Arrange
        ExtractedStudentDto extracted = new ExtractedStudentDto(
                "11223344B", "Lucía", "Pérez Gómez", "lucia@mail.com",
                "611222333", "2005-02-14", null);

        when(aiExtractor.extract(anyString())).thenReturn(List.of(extracted));
        when(studentRepository.existsByEmailIgnoreCase("lucia@mail.com")).thenReturn(true);

        // Act
        ImportPreviewResponseDto result = service.preview(csvFile("student;email\nLucía;lucia@mail.com"), ENROLLMENT_DATE);
        ImportRowDto row = result.getRows().getFirst();

        // Assert
        assertEquals(ImportRowStatus.DUPLICATE, row.getStatus());
        assertTrue(row.getErrors().contains("email | Already exists"));
        assertEquals(1, result.getDuplicateCount());
        assertEquals(0, result.getValidCount());
    }

    @Test
    void preview_marksSecondRowAsDuplicate_whenDniIsRepeatedInFile(){
        // Arrange
        ExtractedStudentDto ex1 = new ExtractedStudentDto(
                "11223344B", "Lucía", "Pérez Gómez", "lucia@mail.com",
                "611222333", "2005-02-14", null);

        ExtractedStudentDto ex2 = new ExtractedStudentDto(
                "11223344B", "Juan", "Pérez Gómez", "juan@mail.com",
                "611222333", "2005-02-14", null);

        when(aiExtractor.extract(anyString())).thenReturn(List.of(ex1, ex2));

        // Act
        ImportPreviewResponseDto result = service.preview(csvFile("student;dni\nLucía;11223344B\nJuan;11223344B"), ENROLLMENT_DATE);

        // Assert
        assertEquals(ImportRowStatus.VALID, result.getRows().get(0).getStatus());
        assertEquals(ImportRowStatus.DUPLICATE, result.getRows().get(1).getStatus());
        assertTrue(result.getRows().get(1).getErrors().contains("dni | Repeated in the file"));
        assertEquals(1, result.getValidCount());
        assertEquals(1, result.getDuplicateCount());
    }

    @Test
    void preview_marksRowAsInvalid_whenBirthdayCannotBeParsed(){
        // Arrange
        ExtractedStudentDto ex1 = new ExtractedStudentDto(
                "22334455Y", "Juan", "Pérez Gómez", "juan@mail.com",
                "611222333", "2005-02-14", null);

        ExtractedStudentDto ex2 = new ExtractedStudentDto(
                "11223344B", "Lucía", "Pérez Gómez", "lucia@mail.com",
                "611222333", "14 de febrero del 2005", null);


        when(aiExtractor.extract(anyString())).thenReturn(List.of(ex1, ex2));

        // Act
        ImportPreviewResponseDto result = service.preview(csvFile("student;birthday\nJuan;2005-02-14\nLucía;14 de febrero del 2005"), ENROLLMENT_DATE);

        // Assert
        assertEquals(ImportRowStatus.VALID, result.getRows().get(0).getStatus());
        assertEquals(ImportRowStatus.INVALID, result.getRows().get(1).getStatus());
        assertTrue(result.getRows().get(1).getErrors().contains("birthday | Invalid date: 14 de febrero del 2005"));
        assertEquals(1, result.getValidCount());
        assertEquals(1, result.getInvalidCount());
    }

    @Test
    void preview_usesDefaultEnrollmentDate_whenFileHasNone(){
        // Arrange
        ExtractedStudentDto extracted = new ExtractedStudentDto(
                "22334455Y", "Juan", "Pérez Gómez", "juan@mail.com",
                "611222333", "2005-02-14", null);
        when(aiExtractor.extract(anyString())).thenReturn(List.of(extracted));

        // Act
        ImportPreviewResponseDto result = service.preview(csvFile("student;dni\nJuan;22334455Y"), ENROLLMENT_DATE);
        ImportRowDto row = result.getRows().getFirst();
        StudentRequestDto dto = row.getData();

        // Assert
        assertEquals(ImportRowStatus.VALID, row.getStatus());
        assertEquals(ENROLLMENT_DATE, dto.getEnrollmentDate());
        assertTrue(row.getErrors().isEmpty());
        assertEquals(1, result.getValidCount());
    }

    @Test
    void confirm_createsStudent_whenRowIsValid(){
        // Arrange
        StudentRequestDto student = validStudent("22334455Y", "juan@mail.com");
        List<StudentRequestDto> students = List.of(student);

        // Act
        ImportResultResponseDto result = service.confirm(students);

        // Assert
        verify(studentService).create(student);
        assertEquals(1, result.getCreatedCount());
        assertEquals(0, result.getFailedRows().size());
    }

    @Test
    void confirm_skipsCreate_whenRowIsInvalid(){
        // Arrange
        StudentRequestDto invalidStudent = validStudent("12345678X", "juan@mail.com");
        List<StudentRequestDto> students = List.of(invalidStudent);

        // Act
        ImportResultResponseDto result = service.confirm(students);

        // Assert
        verify(studentService, never()).create(any());
        assertEquals(ImportRowStatus.INVALID, result.getFailedRows().getFirst().getStatus());
        assertTrue(result.getFailedRows().getFirst().getErrors().contains("dni | Invalid DNI"));
        assertEquals(1, result.getFailedRows().size());
        assertEquals(0, result.getCreatedCount());
    }

    @Test
    void confirm_continuesWithNextRows_whenCreateThrowsDuplicate(){
        // Arrange
        StudentRequestDto student1 = validStudent("22334455Y", "juan@mail.com");
        StudentRequestDto student2 = validStudent("11223344B", "lucia@mail.com");
        List<StudentRequestDto> students = List.of(student1, student2);

        when(studentService.create(student1))
                .thenThrow(new DuplicateResourceException("DNI or Email already exists"));

        // Act
        ImportResultResponseDto result = service.confirm(students);

        // Assert
        verify(studentService).create(student1);
        verify(studentService).create(student2);
        assertEquals(ImportRowStatus.DUPLICATE, result.getFailedRows().getFirst().getStatus());
        assertTrue(result.getFailedRows().getFirst().getErrors().contains("DNI or Email already exists"));
        assertEquals(1, result.getFailedRows().size());
        assertEquals(1, result.getCreatedCount());
    }
    private MockMultipartFile csvFile(String content) {
        return new MockMultipartFile("file", "students.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));
    }

    private StudentRequestDto validStudent(String dni, String email) {
        StudentRequestDto student = new StudentRequestDto();
        student.setDni(dni);
        student.setName("Juan");
        student.setLastName("Pérez Gómez");
        student.setEmail(email);
        student.setPhone("611222333");
        student.setBirthday(LocalDate.of(2005, 2, 14));
        student.setEnrollmentDate(ENROLLMENT_DATE);
        return student;
    }
}