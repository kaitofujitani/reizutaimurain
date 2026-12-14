package com.example.reizutaimurain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;

/**
 * エラーのときに返す形（docs/api.md「2.1 エラーの形」）。
 * fields は入力欄ごとの理由。欄ごとに出さないエラーでは省く
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(String error, Map<String, String> fields) {

    public ErrorResponse(String error) {
        this(error, null);
    }
}
