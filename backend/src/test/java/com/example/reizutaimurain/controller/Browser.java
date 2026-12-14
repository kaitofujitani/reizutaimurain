package com.example.reizutaimurain.controller;

import jakarta.servlet.http.Cookie;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * テスト用のブラウザ。受け取った Cookie を覚えて次のリクエストに付け、
 * GET 以外では画面と同じように XSRF-TOKEN の値をヘッダー X-XSRF-TOKEN に付けて送る
 */
class Browser {

    private final MockMvc mockMvc;
    private final Map<String, String> cookies = new LinkedHashMap<>();

    Browser(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    MvcResult get(String url) throws Exception {
        return send(MockMvcRequestBuilders.get(url), true);
    }

    MvcResult post(String url, String json) throws Exception {
        return send(MockMvcRequestBuilders.request(HttpMethod.POST, url).contentType(MediaType.APPLICATION_JSON).content(json), true);
    }

    /** CSRF 対策のトークンを付けずに送る */
    MvcResult postWithoutCsrf(String url, String json) throws Exception {
        return send(MockMvcRequestBuilders.request(HttpMethod.POST, url).contentType(MediaType.APPLICATION_JSON).content(json), false);
    }

    String cookie(String name) {
        return cookies.get(name);
    }

    void setCookie(String name, String value) {
        cookies.put(name, value);
    }

    /** ブラウザを閉じたとき：有効期限のない Cookie（セッション Cookie）は消える */
    void closeAndReopen(List<String> sessionCookieNames) {
        sessionCookieNames.forEach(cookies::remove);
    }

    private MvcResult send(MockHttpServletRequestBuilder builder, boolean withCsrf) throws Exception {
        cookies.forEach((name, value) -> builder.cookie(new Cookie(name, value)));
        if (withCsrf && cookies.containsKey("XSRF-TOKEN")) {
            builder.header("X-XSRF-TOKEN", cookies.get("XSRF-TOKEN"));
        }
        MvcResult result = mockMvc.perform(builder).andReturn();
        for (String line : result.getResponse().getHeaders("Set-Cookie")) {
            String[] nameValue = line.split(";", 2)[0].split("=", 2);
            String name = nameValue[0].trim();
            String value = nameValue.length > 1 ? nameValue[1] : "";
            if (line.contains("Max-Age=0") || value.isEmpty()) {
                cookies.remove(name);
            } else {
                cookies.put(name, value);
            }
        }
        return result;
    }
}
