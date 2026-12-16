package com.example.reizutaimurain.dto;

import java.util.List;

/**
 * 20件ずつ返す一覧（docs/api.md「2.3 続きの読み込み」）。
 * 続きは nextCursor を ?cursor= に付けて読む。nextCursor が null なら続きはない
 */
public record PageResponse<T>(List<T> items, String nextCursor) {
}
