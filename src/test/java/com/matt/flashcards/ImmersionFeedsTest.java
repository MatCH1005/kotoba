package com.matt.flashcards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ImmersionFeedsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 1);

    private static final ImmersionGuide.Material CHANNEL = new ImmersionGuide.Material("Japanese with Shun",
            ImmersionGuide.Type.WATCHING, ImmersionGuide.Level.EASY, "A YouTube channel.",
            "https://www.youtube.com/@JapanesewithShun", "shun.png",
            "https://www.youtube.com/feeds/videos.xml?channel_id=UCu6sZrHyl4hSS2PvlUo2XZA", null, null);

    private static final ImmersionGuide.Material PODCAST = new ImmersionGuide.Material("Nihongo con Teppei",
            ImmersionGuide.Type.LISTENING, ImmersionGuide.Level.BEGINNER, "A podcast.",
            "https://nihongoconteppei.com/", "teppei.png", "https://nihongoconteppei.com/feed/podcast", null,
            null);

    /** A YouTube channel's feed, shortened from a real one. */
    private static String youTubeFeed(int videos) {
        StringBuilder feed = new StringBuilder("""
                <?xml version="1.0" encoding="UTF-8"?>
                <feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/"
                      xmlns="http://www.w3.org/2005/Atom">
                 <title>Japanese with Shun</title>
                """);
        for (int i = 1; i <= videos; i++) {
            feed.append("""
                     <entry>
                      <title>Video %d</title>
                      <link rel="alternate" href="https://www.youtube.com/watch?v=video%d"/>
                      <published>2026-10-%02dT09:00:00+00:00</published>
                      <media:group>
                       <media:thumbnail url="https://i4.ytimg.com/vi/video%d/hqdefault.jpg" width="480" height="360"/>
                      </media:group>
                     </entry>
                    """.formatted(i, i, i, i));
        }
        return feed.append("</feed>").toString();
    }

    @Test
    void readsTheNewestVideosFromAYouTubeChannel() throws IOException {
        List<ImmersionGuide.Material> videos = ImmersionFeeds.newestItems(CHANNEL, youTubeFeed(6), TODAY);

        assertEquals(ImmersionFeeds.NEWEST_PER_SOURCE, videos.size());
        ImmersionGuide.Material newest = videos.getFirst();
        assertEquals("Video 6", newest.name());
        assertEquals("https://www.youtube.com/watch?v=video6", newest.url());
        assertEquals("https://i4.ytimg.com/vi/video6/hqdefault.jpg", newest.thumbnail());
        assertEquals("2026-10-06", newest.published());
        assertEquals(ImmersionGuide.Type.WATCHING, newest.type());
        assertEquals(ImmersionGuide.Level.EASY, newest.level());
        assertEquals("New from Japanese with Shun.", newest.description());
        assertTrue(newest.isNew());
    }

    @Test
    void aChannelThatStoppedPostingHasNothingNew() throws IOException {
        // The real Onomappu channel's newest video was "My Last YouTube Video", 14 months old.
        List<ImmersionGuide.Material> videos =
                ImmersionFeeds.newestItems(CHANNEL, youTubeFeed(6), TODAY.plusMonths(ImmersionFeeds.NEW_FOR_MONTHS));

        assertEquals(List.of(), videos);
    }

    @Test
    void readsPodcastEpisodesAndUsesThePodcastsPictureWhenAnEpisodeHasNone() throws IOException {
        String feed = """
                <?xml version="1.0" encoding="UTF-8"?>
                <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
                <channel>
                 <item>
                  <title>#1609「音楽シリーズ③」</title>
                  <link>https://nihongoconteppei.com/2026/11/01/1609/</link>
                  <pubDate>Sun, 01 Nov 2026 00:25:46 +0000</pubDate>
                 </item>
                 <item>
                  <title>An episode with a plain web link</title>
                  <link>http://nihongoconteppei.com/old/</link>
                  <pubDate>Thu, 29 Oct 2026 23:25:47 +0000</pubDate>
                 </item>
                </channel>
                </rss>
                """;

        List<ImmersionGuide.Material> episodes = ImmersionFeeds.newestItems(PODCAST, feed, TODAY);

        assertEquals(1, episodes.size(), "the episode without a secure link is skipped");
        assertEquals("#1609「音楽シリーズ③」", episodes.getFirst().name());
        assertEquals("2026-11-01", episodes.getFirst().published());
        assertEquals("teppei.png", episodes.getFirst().thumbnail());
        assertEquals(ImmersionGuide.Type.LISTENING, episodes.getFirst().type());
    }

    @Test
    void aFeedThatTriesToReadOtherFilesIsRefused() {
        String feed = """
                <?xml version="1.0"?>
                <!DOCTYPE feed [<!ENTITY secret SYSTEM "file:///C:/Windows/win.ini">]>
                <feed><entry><title>&secret;</title></entry></feed>
                """;

        assertThrows(IOException.class, () -> ImmersionFeeds.newestItems(CHANNEL, feed, TODAY));
    }

    @Test
    void somethingThatIsNotAFeedIsAnError() {
        assertThrows(IOException.class, () -> ImmersionFeeds.newestItems(CHANNEL, "<html><body>Not found", TODAY));
    }
}
