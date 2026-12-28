package com.example.reizutaimurain.validation;

import java.text.BreakIterator;

/** 文字数の数え方と、空白・改行の扱いを画面とそろえる */
public final class TextLength {

    /** 見えない文字 U+FEFF（BOM）。Java では空白ではないが、JavaScript の trim() は空白として取り除く */
    private static final int ZERO_WIDTH_NO_BREAK_SPACE = 0xFEFF;

    private TextLength() {
    }

    /**
     * 空白と改行だけ（または空）か。画面（JavaScript の trim()）と同じく、
     * NBSP（U+00A0）や全角スペースなどの Unicode の空白も空白として扱う。
     * Java の isBlank() は NBSP を空白と見なさないので使わない
     */
    public static boolean isBlank(String text) {
        return text.codePoints().allMatch(TextLength::isSpace);
    }

    /** 前後の空白と改行を取り除く。空白の基準は isBlank と同じ（Java の strip() は NBSP などを残すので使わない） */
    public static String strip(String text) {
        int start = 0;
        int end = text.length();
        // 空白はどれも char 1つ分なので、1つずつ見てよい
        while (start < end && isSpace(text.charAt(start))) {
            start++;
        }
        while (start < end && isSpace(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(start, end);
    }

    private static boolean isSpace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint) || codePoint == ZERO_WIDTH_NO_BREAK_SPACE;
    }

    /**
     * 改行を \n にそろえる。multipart/form-data で送ると、ブラウザが改行を \r\n に変えるため
     * （JSON で送る API と保存の形をそろえる）
     */
    public static String normalizeNewlines(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n');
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
