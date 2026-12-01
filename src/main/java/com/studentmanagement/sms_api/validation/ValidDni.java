package com.studentmanagement.sms_api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = DniValidator.class)
public @interface ValidDni {
    String message() default "Invalid DNI";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
