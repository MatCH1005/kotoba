package com.matt.flashcards;

import java.io.IOException;
import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Fetches the newest videos and episodes from the hand-picked sources that have a feed: YouTube
 * channels (an Atom feed YouTube publishes for every channel, no key needed) and podcasts (RSS).
 * Each new item takes its kind and level from its source, since nobody has checked it by hand.
 */
final class ImmersionFeeds {

    /** How many of each source's newest items to show, so one busy channel doesn't fill the page. */
    static final int NEWEST_PER_SOURCE = 4;
    /** Items older than this aren't new (a channel that stopped posting would otherwise show year-old videos). */
    static final int NEW_FOR_MONTHS = 6;

    /**
     * The result of checking every source: the new items, newest first, how many sources were
     * checked, and how many of those couldn't be reached.
     */
    record Fetched(List<ImmersionGuide.Material> items, int sourcesChecked, int sourcesFailed) {
    }

    private ImmersionFeeds() {
    }

    /** Checks every source in {@code materials} that has a feed, all at once, in the background. */
    static CompletableFuture<Fetched> fetchAll(HttpClient http, List<ImmersionGuide.Material> materials) {
        List<CompletableFuture<List<ImmersionGuide.Material>>> checks = materials.stream()
                .filter(material -> material.feed() != null)
                .map(source -> fetch(http, source))
                .toList();
        return CompletableFuture.allOf(checks.toArray(CompletableFuture[]::new)).thenApply(done -> {
            List<ImmersionGuide.Material> items = new ArrayList<>();
            int failed = 0;
            for (CompletableFuture<List<ImmersionGuide.Material>> check : checks) {
                List<ImmersionGuide.Material> found = check.join();
                if (found == null) {
                    failed++;
                } else {
                    items.addAll(found);
                }
            }
            items.sort(Comparator.comparing(ImmersionGuide.Material::published).reversed());
            return new Fetched(List.copyOf(items), checks.size(), failed);
        });
    }

    /** One source's newest items, or null if its feed couldn't be fetched or read. */
    private static CompletableFuture<List<ImmersionGuide.Material>> fetch(HttpClient http,
            ImmersionGuide.Material source) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(source.feed()))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", "Mozilla/5.0 (Japanese Flashcards)")
                .GET()
                .build();
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() != 200) {
                        return null;
                    }
                    try {
                        return newestItems(source, response.body(), LocalDate.now());
                    } catch (IOException e) {
                        return null;
                    }
                })
                .exceptionally(error -> null);
    }

    /**
     * Reads a YouTube (Atom) or podcast (RSS) feed into {@code source}'s newest items, at most
     * {@link #NEWEST_PER_SOURCE}, newest first. Items without a secure link or a date, or older than
     * {@link #NEW_FOR_MONTHS} months before {@code today}, are skipped; an item without a picture
     * uses its source's.
     */
    static List<ImmersionGuide.Material> newestItems(ImmersionGuide.Material source, String feed, LocalDate today)
            throws IOException {
        Document document = parse(feed);
        List<ImmersionGuide.Material> items = new ArrayList<>();
        NodeList entries = document.getElementsByTagName("entry");
        for (int i = 0; i < entries.getLength(); i++) {
            Element entry = (Element) entries.item(i);
            Element link = first(entry, "link");
            Element thumbnail = first(entry, "media:thumbnail");
            addItem(items, source, text(entry, "title"), link == null ? null : link.getAttribute("href"),
                    atomDate(text(entry, "published")), thumbnail == null ? null : thumbnail.getAttribute("url"));
        }
        NodeList rssItems = document.getElementsByTagName("item");
        for (int i = 0; i < rssItems.getLength(); i++) {
            Element item = (Element) rssItems.item(i);
            Element image = first(item, "itunes:image");
            addItem(items, source, text(item, "title"), text(item, "link"), rssDate(text(item, "pubDate")),
                    image == null ? null : image.getAttribute("href"));
        }
        String oldest = today.minusMonths(NEW_FOR_MONTHS).toString();
        items.removeIf(item -> item.published().compareTo(oldest) < 0);
        items.sort(Comparator.comparing(ImmersionGuide.Material::published).reversed());
        return List.copyOf(items.subList(0, Math.min(NEWEST_PER_SOURCE, items.size())));
    }

    private static void addItem(List<ImmersionGuide.Material> items, ImmersionGuide.Material source, String title,
            String link, LocalDate published, String picture) {
        if (title == null || title.isBlank() || link == null || !link.startsWith("https://") || published == null) {
            return;
        }
        String thumbnail = picture != null && picture.startsWith("https://") ? picture : source.thumbnail();
        items.add(new ImmersionGuide.Material(title.strip(), source.type(), source.level(),
                Text.in(Language.ENGLISH, "immersion.newFrom", source.name()), link.strip(), thumbnail, null,
                published.toString(), Text.in(Language.TRADITIONAL_CHINESE, "immersion.newFrom", source.name())));
    }

    private static Document parse(String feed) throws IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            // A feed comes from the internet, so it may not pull in other files or define its own entities.
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setExpandEntityReferences(false);
            factory.setXIncludeAware(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            // Report a broken feed as an exception only, without the parser also printing it to the console.
            builder.setErrorHandler(new DefaultHandler());
            return builder.parse(new InputSource(new StringReader(feed)));
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException("The feed couldn't be read.", e);
        }
    }

    private static Element first(Element parent, String tag) {
        NodeList found = parent.getElementsByTagName(tag);
        return found.getLength() == 0 ? null : (Element) found.item(0);
    }

    private static String text(Element parent, String tag) {
        Element element = first(parent, tag);
        return element == null ? null : element.getTextContent();
    }

    /** A YouTube date, such as 2026-10-30T09:00:00+00:00. */
    private static LocalDate atomDate(String date) {
        try {
            return date == null ? null : OffsetDateTime.parse(date.strip()).toLocalDate();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** A podcast date, such as Sun, 01 Nov 2026 00:25:46 +0000. */
    private static LocalDate rssDate(String date) {
        try {
            return date == null ? null
                    : ZonedDateTime.parse(date.strip(), DateTimeFormatter.RFC_1123_DATE_TIME).toLocalDate();
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
