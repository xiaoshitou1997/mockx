package io.mockx.service.service;

public record TurnPart(String type, String text, String dataUrl) {

    public static TurnPart text(String text) {
        return new TurnPart("text", text, null);
    }

    public static TurnPart imageUrl(String dataUrl) {
        return new TurnPart("image_url", null, dataUrl);
    }
}
