package com.backlogr.intelligence.domain;

import java.util.Objects;

/** Provider-neutral parts of one AI message. */
public sealed interface AiContentPart permits AiContentPart.Text, AiContentPart.Image {

    static Text text(String text) {
        return new Text(text);
    }

    static Image image(String url, ImageDetail detail) {
        return new Image(url, detail);
    }

    record Text(String text) implements AiContentPart {
        public Text {
            Objects.requireNonNull(text, "text");
        }
    }

    record Image(String url, ImageDetail detail) implements AiContentPart {
        public Image {
            Objects.requireNonNull(url, "url");
            Objects.requireNonNull(detail, "detail");
        }
    }

    enum ImageDetail {
        AUTO,
        LOW,
        HIGH
    }
}
