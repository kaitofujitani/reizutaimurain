package com.example.reizutaimurain.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 前後の空白を除いた文字数が min〜max か（見た目の1文字を1文字として数える）。null は 0 文字として扱う
 */
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = GraphemeLength.Validator.class)
public @interface GraphemeLength {

    int min() default 0;

    int max();

    String message();

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<GraphemeLength, String> {

        private int min;
        private int max;

        @Override
        public void initialize(GraphemeLength annotation) {
            min = annotation.min();
            max = annotation.max();
        }

        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            int length = value == null ? 0 : TextLength.graphemes(value.strip());
            return length >= min && length <= max;
        }
    }
}
