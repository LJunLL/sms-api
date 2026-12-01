package com.studentmanagement.sms_api.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.util.StringUtils;

public class DniValidator implements ConstraintValidator<ValidDni, String> {
    private static final String LETTERS = "TRWAGMYFPDXBNJZSQVHLCKE";

    @Override
    public boolean isValid(String dni, ConstraintValidatorContext context){
        if(dni == null || dni.isBlank()){
            return true;
        }

        if (!dni.matches("\\d{8}[A-Z]")) {
            return false;
        }

        int number = Integer.parseInt(dni.substring(0,8));
        int result = number % 23;

        return dni.charAt(8) == LETTERS.charAt(result);
    }
}
