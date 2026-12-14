package com.example.reizutaimurain.service;

import java.util.Map;

/** ユーザー名・メールアドレスがすでに使われている（409）。fields は欄ごとの理由 */
public class DuplicateUserException extends RuntimeException {

    private final Map<String, String> fields;

    public DuplicateUserException(Map<String, String> fields) {
        super("duplicate user: " + fields.keySet());
        this.fields = Map.copyOf(fields);
    }

    public Map<String, String> getFields() {
        return fields;
    }
}
