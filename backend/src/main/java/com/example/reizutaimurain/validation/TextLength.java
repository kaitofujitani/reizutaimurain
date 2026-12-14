package com.example.reizutaimurain.validation;

import java.text.BreakIterator;

/** 文字数の数え方をそろえる */
public final class TextLength {

    private TextLength() {
    }

    /**
     * 見た目の1文字を1文字として数える（絵文字や結合文字も1文字。docs/api.md「2. 共通のルール」）。
     * 画面（Intl.Segmenter）と同じ数え方にする
     */
    public static int graphemes(String text) {
        BreakIterator iterator = BreakIterator.getCharacterInstance();
        iterator.setText(text);
        int count = 0;
        while (iterator.next() != BreakIterator.DONE) {
            count++;
        }
        return count;
    }
}
