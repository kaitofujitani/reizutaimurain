package com.example.reizutaimurain.controller;

import com.example.reizutaimurain.dto.ErrorResponse;
import com.example.reizutaimurain.service.DuplicateUserException;
import com.example.reizutaimurain.service.InvalidInputException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** エラーを docs/api.md「2.1 エラーの形」・「2.2 状態コード」で返す */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** 入力のルール違反（400）。欄ごとの理由を fields に入れる。1つの欄に理由が複数あれば最初の1つ */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse invalid(MethodArgumentNotValidException e) {
        Map<String, String> fields = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors()
                .forEach(error -> fields.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return new ErrorResponse("入力に誤りがあります", fields);
    }

    /** ユーザー名・メールアドレスがすでに使われている（409） */
    @ExceptionHandler(DuplicateUserException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse duplicate(DuplicateUserException e) {
        return new ErrorResponse("入力に誤りがあります", e.getFields());
    }

    /** 送られた内容が正しくない（400）。入力欄ごとに分けないエラー（投稿の本文など） */
    @ExceptionHandler(InvalidInputException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse invalidInput(InvalidInputException e) {
        return new ErrorResponse(e.getMessage());
    }

    /** メールアドレスまたはパスワードが違う（401）。どちらが違うかは教えない */
    @ExceptionHandler(AuthenticationException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ErrorResponse badCredentials(AuthenticationException e) {
        return new ErrorResponse("メールアドレスまたはパスワードが違います");
    }

    /** JSON の形が正しくない（400） */
    @ExceptionHandler({HttpMessageNotReadableException.class, HttpMediaTypeNotSupportedException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse unreadable(Exception e) {
        return new ErrorResponse("送られた内容が正しくありません");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse notFound(NoResourceFoundException e) {
        return new ErrorResponse("見つかりません");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    @ResponseStatus(HttpStatus.METHOD_NOT_ALLOWED)
    public ErrorResponse methodNotAllowed(HttpRequestMethodNotSupportedException e) {
        return new ErrorResponse("この操作はできません");
    }

    /** 思わぬエラー（500）。中身は画面に出さず、ログに残す */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorResponse unexpected(Exception e) {
        log.error("unexpected error", e);
        return new ErrorResponse("サーバーでエラーが起きました");
    }
}
