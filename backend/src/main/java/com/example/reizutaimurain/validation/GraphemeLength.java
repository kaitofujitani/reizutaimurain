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
 * 前後の空白を除いた文字数が min〜max か（見た目の1文字を1文字として数える）。null は 0 文字として扱う。
 * nullable = true なら null は確かめない（変える項目だけ送る API で、送らなかった項目に使う）
 */
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = GraphemeLength.Validator.class)
public @interface GraphemeLength {

    int min() default 0;

    int max();

    boolean nullable() default false;

    String message();

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<GraphemeLength, String> {

        private int min;
        private int max;
        private boolean nullable;

        @Override
        public void initialize(GraphemeLength annotation) {
            min = annotation.min();
            max = annotation.max();
            nullable = annotation.nullable();
        }

        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            if (value == null && nullable) {
                return true;
            }
            int length = value == null ? 0 : TextLength.graphemes(TextLength.strip(value));
            return length >= min && length <= max;
        }
    }
}
