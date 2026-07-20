package com.backlogr.connections.providers.github;

import com.backlogr.tickets.domain.TicketMedia;
import com.backlogr.tickets.domain.TicketMediaOrigin;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class GitHubTicketMediaExtractorTest {

    @Test
    void extractsMarkdownAndHtmlImagesInContentOrder() {
        String content = """
                ![Login failure](https://github.com/user-attachments/assets/first.png)

                <img width="711" alt="Settings screen" src="https://github.com/user-attachments/assets/second" />
                """;

        List<TicketMedia> media = GitHubTicketMediaExtractor.extract(
                content, TicketMediaOrigin.DESCRIPTION, null, "reporter", "reporter@example.com");

        assertEquals(2, media.size());
        assertEquals("description-image-1", media.get(0).id());
        assertEquals("https://github.com/user-attachments/assets/first.png", media.get(0).url());
        assertEquals("image/png", media.get(0).mimeType());
        assertEquals("Login failure", media.get(0).altText());
        assertEquals("https://github.com/user-attachments/assets/second", media.get(1).url());
        assertNull(media.get(1).mimeType());
        assertEquals("Settings screen", media.get(1).altText());
        assertEquals("reporter@example.com", media.get(1).authorEmail());
    }

    @Test
    void keepsCommentProvenanceAndIgnoresDuplicatesAndUnsafeUrls() {
        String content = """
                ![First](https://example.com/screenshot.webp)
                <img src="https://example.com/screenshot.webp" alt="Duplicate">
                ![Local](./local-image.png)
                <img src="data:image/png;base64,unsafe" alt="Inline">
                """;

        List<TicketMedia> media = GitHubTicketMediaExtractor.extract(
                content, TicketMediaOrigin.COMMENT, "9001", "reviewer", null);

        assertEquals(1, media.size());
        assertEquals("comment-9001-image-1", media.getFirst().id());
        assertEquals(TicketMediaOrigin.COMMENT, media.getFirst().origin());
        assertEquals("9001", media.getFirst().commentId());
        assertEquals("reviewer", media.getFirst().authorName());
        assertEquals("image/webp", media.getFirst().mimeType());
    }

    @Test
    void extractsAllFiveScreenshotsWithoutCappingAtTheProviderBoundary() {
        String content = """
                ![Step 1](https://example.com/step-1.png)
                ![Step 2](https://example.com/step-2.png)
                ![Step 3](https://example.com/step-3.png)
                ![Step 4](https://example.com/step-4.png)
                ![Step 5](https://example.com/step-5.png)
                """;

        List<TicketMedia> media = GitHubTicketMediaExtractor.extract(
                content, TicketMediaOrigin.DESCRIPTION, null, "reporter", null);

        assertEquals(5, media.size());
        assertEquals("https://example.com/step-1.png", media.getFirst().url());
        assertEquals("https://example.com/step-5.png", media.getLast().url());
    }
}
