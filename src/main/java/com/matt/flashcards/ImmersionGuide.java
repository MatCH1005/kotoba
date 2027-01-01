package com.matt.flashcards;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The hand-picked free places to read, hear, and watch real Japanese, bundled with the app in
 * {@code immersion.json}. Each link was checked to open the site it names.
 */
final class ImmersionGuide {

    private static final String RESOURCE = "immersion.json";

    /** How a material is taken in, with its name and a Japanese verb for its icon. */
    enum Type {
        READING("読む"),
        LISTENING("聞く"),
        WATCHING("見る"),
        SONGS("歌う");

        private final String japanese;

        Type(String japanese) {
            this.japanese = japanese;
        }

        String japanese() {
            return japanese;
        }

        @Override
        public String toString() {
            return Text.get("type." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** How much Japanese a material expects, easiest first. */
    enum Level {
        BEGINNER,
        EASY,
        INTERMEDIATE;

        private String key() {
            return "level." + name().toLowerCase(Locale.ROOT);
        }

        /** When the level is right, in plain words, for a beginner who doesn't know the labels. */
        String meaning() {
            return Text.get(key() + ".meaning");
        }

        @Override
        public String toString() {
            return Text.get(key());
        }
    }

    /**
     * One place to immerse: what it is, how hard, and where. {@code thumbnail} is the file name of
     * its picture, bundled in the {@code immersion} folder beside {@code immersion.json}, or the web
     * address of a fetched item's picture. A hand-picked source with a {@code feed} (a YouTube
     * channel's or a podcast's) has its newest items fetched by {@link ImmersionFeeds}; those items
     * have the date they came out as {@code published} (such as 2026-11-01), and hand-picked ones don't.
     */
    record Material(String name, Type type, Level level, String description, String url, String thumbnail,
            String feed, String published, String descriptionZh) {

        /** Whether this is a new item fetched from a source, rather than one of the hand-picked materials. */
        boolean isNew() {
            return published != null;
        }

        /** What it is, in Traditional Chinese when that is chosen and written, otherwise in English. */
        String shownDescription() {
            return Text.language() == Language.TRADITIONAL_CHINESE && descriptionZh != null ? descriptionZh
                    : description;
        }
    }

    /** Where {@code material}'s picture is, or null if it has none or the bundled file is missing. */
    static URL thumbnailOf(Material material) {
        if (material.thumbnail() == null) {
            return null;
        }
        if (material.thumbnail().startsWith("https://")) {
            try {
                return URI.create(material.thumbnail()).toURL();
            } catch (IllegalArgumentException | MalformedURLException e) {
                return null;
            }
        }
        return ImmersionGuide.class.getResource("immersion/" + material.thumbnail());
    }

    private ImmersionGuide() {
    }

    /**
     * A tile's kind and level, such as "Reading · Easy"; a song's level is how hard its lyrics are,
     * and a fetched item also says it is new and how long ago it came out.
     */
    static String kindAndLevel(Material material, LocalDate today) {
        String level = material.type() == Type.SONGS ? Text.get("immersion.lyrics", material.level())
                : material.level().toString();
        String kind = material.type() + " · " + level;
        if (material.isNew()) {
            kind += " · " + Text.get("immersion.newAge", age(LocalDate.parse(material.published()), today));
        }
        return kind;
    }

    /** How long ago {@code day} was, in plain words: "today", "yesterday", "5 days ago", "3 weeks ago". */
    static String age(LocalDate day, LocalDate today) {
        long days = ChronoUnit.DAYS.between(day, today);
        if (days <= 0) {
            return Text.get("immersion.today");
        }
        if (days == 1) {
            return Text.get("immersion.yesterday");
        }
        if (days < 14) {
            return Text.get("immersion.daysAgo", days);
        }
        if (days < 60) {
            return Text.get("immersion.weeksAgo", days / 7);
        }
        return Text.get("immersion.monthsAgo", days / 30);
    }

    /** Which materials to show: all of them, only those fetched from the sources, or only the hand-picked. */
    enum Show {
        ALL,
        NEW,
        HAND_PICKED;

        boolean includes(Material material) {
            return this == ALL || material.isNew() == (this == NEW);
        }

        @Override
        public String toString() {
            return Text.get("show." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** The materials bundled with the app, in the order they are listed. */
    static List<Material> load() throws IOException {
        try (InputStream resource = ImmersionGuide.class.getResourceAsStream(RESOURCE)) {
            if (resource == null) {
                throw new IOException(Text.get("immersion.missing"));
            }
            Reader reader = new InputStreamReader(resource, StandardCharsets.UTF_8);
            List<Material> materials = new Gson().fromJson(reader, new TypeToken<List<Material>>() {}.getType());
            if (materials == null) {
                throw new IOException(Text.get("immersion.empty"));
            }
            return List.copyOf(materials);
        } catch (JsonParseException e) {
            throw new IOException(Text.get("immersion.damaged"), e);
        }
    }

    /** Mastered words before Home's picks move up from Beginner to Easy materials. */
    static final int MASTERED_FOR_EASY = 200;

    /** The level to suggest to someone who has mastered {@code mastered} words. */
    static Level levelFor(long mastered) {
        return mastered < MASTERED_FOR_EASY ? Level.BEGINNER : Level.EASY;
    }

    /**
     * Home's "Immersion for you": one material of each type at {@code level} (or the nearest
     * easier level if none), a different one each day so the suggestions change.
     */
    static List<Material> picksFor(List<Material> materials, Level level, LocalDate day) {
        List<Material> picks = new ArrayList<>();
        for (Type type : Type.values()) {
            for (int easier = level.ordinal(); easier >= 0; easier--) {
                List<Material> choices = filter(materials, type, Level.values()[easier]);
                if (!choices.isEmpty()) {
                    picks.add(choices.get((int) (day.toEpochDay() % choices.size())));
                    break;
                }
            }
        }
        return picks;
    }

    /** The materials of {@code type} (or every type, if null) at {@code level} (or every level, if null). */
    static List<Material> filter(List<Material> materials, Type type, Level level) {
        return materials.stream()
                .filter(material -> type == null || material.type() == type)
                .filter(material -> level == null || material.level() == level)
                .toList();
    }
}
