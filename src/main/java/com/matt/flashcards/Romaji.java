package com.matt.flashcards;

import java.util.Map;

/**
 * Writes hiragana or katakana in Hepburn romaji, such as きょう → kyou. Words are expected to be
 * separated by spaces, so that the particles は, へ, and を on their own read wa, e, and o.
 * Characters that aren't kana (kanji, letters, numbers) are kept as they are.
 */
final class Romaji {

    private static final Map<Character, String> SYLLABLES = Map.ofEntries(
            Map.entry('あ', "a"), Map.entry('い', "i"), Map.entry('う', "u"), Map.entry('え', "e"), Map.entry('お', "o"),
            Map.entry('か', "ka"), Map.entry('き', "ki"), Map.entry('く', "ku"), Map.entry('け', "ke"), Map.entry('こ', "ko"),
            Map.entry('が', "ga"), Map.entry('ぎ', "gi"), Map.entry('ぐ', "gu"), Map.entry('げ', "ge"), Map.entry('ご', "go"),
            Map.entry('さ', "sa"), Map.entry('し', "shi"), Map.entry('す', "su"), Map.entry('せ', "se"), Map.entry('そ', "so"),
            Map.entry('ざ', "za"), Map.entry('じ', "ji"), Map.entry('ず', "zu"), Map.entry('ぜ', "ze"), Map.entry('ぞ', "zo"),
            Map.entry('た', "ta"), Map.entry('ち', "chi"), Map.entry('つ', "tsu"), Map.entry('て', "te"), Map.entry('と', "to"),
            Map.entry('だ', "da"), Map.entry('ぢ', "ji"), Map.entry('づ', "zu"), Map.entry('で', "de"), Map.entry('ど', "do"),
            Map.entry('な', "na"), Map.entry('に', "ni"), Map.entry('ぬ', "nu"), Map.entry('ね', "ne"), Map.entry('の', "no"),
            Map.entry('は', "ha"), Map.entry('ひ', "hi"), Map.entry('ふ', "fu"), Map.entry('へ', "he"), Map.entry('ほ', "ho"),
            Map.entry('ば', "ba"), Map.entry('び', "bi"), Map.entry('ぶ', "bu"), Map.entry('べ', "be"), Map.entry('ぼ', "bo"),
            Map.entry('ぱ', "pa"), Map.entry('ぴ', "pi"), Map.entry('ぷ', "pu"), Map.entry('ぺ', "pe"), Map.entry('ぽ', "po"),
            Map.entry('ま', "ma"), Map.entry('み', "mi"), Map.entry('む', "mu"), Map.entry('め', "me"), Map.entry('も', "mo"),
            Map.entry('や', "ya"), Map.entry('ゆ', "yu"), Map.entry('よ', "yo"),
            Map.entry('ら', "ra"), Map.entry('り', "ri"), Map.entry('る', "ru"), Map.entry('れ', "re"), Map.entry('ろ', "ro"),
            Map.entry('わ', "wa"), Map.entry('ゐ', "i"), Map.entry('ゑ', "e"), Map.entry('を', "o"), Map.entry('ん', "n"),
            Map.entry('ゔ', "vu"), Map.entry('ゎ', "wa"),
            Map.entry('ぁ', "a"), Map.entry('ぃ', "i"), Map.entry('ぅ', "u"), Map.entry('ぇ', "e"), Map.entry('ぉ', "o"),
            Map.entry('。', ". "), Map.entry('、', ", "), Map.entry('？', "? "), Map.entry('！', "! "),
            Map.entry('「', "\""), Map.entry('」', "\""), Map.entry('　', " "), Map.entry('〜', "~"), Map.entry('・', " "));

    private Romaji() {
    }

    /** {@code kana} in romaji. */
    static String of(String kana) {
        StringBuilder romaji = new StringBuilder();
        for (String word : toHiragana(kana).strip().split(" +")) {
            if (!romaji.isEmpty()) {
                romaji.append(' ');
            }
            // A particle can have punctuation right after it, as in けん さん は？
            String particle = word.replaceFirst("[。、？！]+$", "");
            String punctuation = word.substring(particle.length());
            romaji.append(switch (particle) {
                case "は" -> "wa" + word(punctuation);
                case "へ" -> "e" + word(punctuation);
                case "を" -> "o" + word(punctuation);
                default -> word(word);
            });
        }
        // Punctuation adds its own space; don't double it or leave it at the end.
        return romaji.toString().replaceAll(" {2,}", " ").replaceAll(" ([.,?!])", "$1").strip();
    }

    private static String word(String hiragana) {
        StringBuilder out = new StringBuilder();
        boolean doubleNext = false;
        for (int i = 0; i < hiragana.length(); i++) {
            char c = hiragana.charAt(i);
            if (c == 'っ') {
                doubleNext = true;
                continue;
            }
            if (c == 'ー') {
                char lastVowel = lastVowel(out);
                if (lastVowel != 0) {
                    out.append(lastVowel);
                }
                continue;
            }
            String syllable = SYLLABLES.get(c);
            if (syllable == null) {
                out.append(c);
                doubleNext = false;
                continue;
            }
            // A small ゃ, ゅ, ょ or a small vowel after it makes one combined sound, like きゃ → kya.
            char next = i + 1 < hiragana.length() ? hiragana.charAt(i + 1) : 0;
            String combined = combine(syllable, next);
            if (combined != null) {
                syllable = combined;
                i++;
            }
            if (c == 'ん') {
                char after = i + 1 < hiragana.length() ? hiragana.charAt(i + 1) : 0;
                String afterSyllable = SYLLABLES.get(after);
                // ん before a vowel or y is written n' so it isn't read as part of the next sound.
                if (afterSyllable != null && "aiueoy".indexOf(afterSyllable.charAt(0)) >= 0) {
                    syllable = "n'";
                }
            }
            if (doubleNext) {
                // A small っ doubles the next consonant: きって → kitte, but っち → tchi.
                if (syllable.startsWith("ch")) {
                    out.append('t');
                } else if ("aiueon".indexOf(syllable.charAt(0)) < 0) {
                    out.append(syllable.charAt(0));
                }
                doubleNext = false;
            }
            out.append(syllable);
        }
        return out.toString();
    }

    /** The sound of {@code syllable} followed by the small kana {@code next}, or null if it isn't one. */
    private static String combine(String syllable, char next) {
        String y = switch (next) {
            case 'ゃ' -> "a";
            case 'ゅ' -> "u";
            case 'ょ' -> "o";
            default -> null;
        };
        if (y != null && syllable.length() >= 2 && syllable.endsWith("i")) {
            String start = syllable.substring(0, syllable.length() - 1);
            // しゃ → sha, ちゃ → cha, じゃ → ja; otherwise きゃ → kya.
            return start.equals("sh") || start.equals("ch") || start.equals("j") ? start + y : start + "y" + y;
        }
        String vowel = switch (next) {
            case 'ぁ' -> "a";
            case 'ぃ' -> "i";
            case 'ぅ' -> "u";
            case 'ぇ' -> "e";
            case 'ぉ' -> "o";
            default -> null;
        };
        if (vowel == null) {
            return null;
        }
        // Sounds used in loanwords, such as ファ → fa, ティ → ti, チェ → che, ウィ → wi.
        return switch (syllable) {
            case "fu", "vu", "tsu" -> syllable.substring(0, syllable.length() - 1) + vowel;
            case "te", "de" -> syllable.charAt(0) + vowel;
            case "shi", "chi", "ji" -> syllable.substring(0, syllable.length() - 1) + vowel;
            case "u" -> "w" + vowel;
            default -> null;
        };
    }

    private static char lastVowel(CharSequence text) {
        for (int i = text.length() - 1; i >= 0; i--) {
            if ("aiueo".indexOf(text.charAt(i)) >= 0) {
                return text.charAt(i);
            }
        }
        return 0;
    }

    /** {@code text} with katakana changed to hiragana; everything else is kept. */
    static String toHiragana(String text) {
        StringBuilder hiragana = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            hiragana.append(c >= 'ァ' && c <= 'ヶ' ? (char) (c - 0x60) : c);
        }
        return hiragana.toString();
    }

    /** True if {@code text} has Japanese in it and all of it is kana (no kanji), so it can be read aloud as written. */
    static boolean isAllKana(String text) {
        boolean anyKana = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c >= 'ぁ' && c <= 'ゖ') || (c >= 'ァ' && c <= 'ヺ') || c == 'ー') {
                anyKana = true;
            } else if (c >= '一' && c <= '鿿' || c >= '㐀' && c <= '䶿') {
                return false;
            }
        }
        return anyKana;
    }
}
