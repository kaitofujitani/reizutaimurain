package com.example.reizutaimurain.dto;

import java.util.List;

/**
 * A23 ユーザー検索の結果（docs/api.md「A23」）。20件ずつで、続きは nextPage を ?page= に付けて読む。
 * nextPage が null なら続きはない（並び順が日時ではないので、ほかの一覧と違ってカーソルではなくページ番号を使う）
 */
public record SearchPageResponse(List<UserSummaryResponse> items, Integer nextPage) {
}
