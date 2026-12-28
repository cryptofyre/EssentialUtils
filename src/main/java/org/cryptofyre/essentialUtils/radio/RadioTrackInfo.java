package org.cryptofyre.essentialUtils.radio;

/**
 * Immutable metadata snapshot for the currently broadcasting track.
 */
public record RadioTrackInfo(
    String title,
    String artist,
    String album,
    String station,
    boolean playing
) {
    public static final RadioTrackInfo IDLE = new RadioTrackInfo("", "", "", "", false);

    public String formatDisplayLine() {
        if (title == null || title.isBlank()) {
            return station != null && !station.isBlank() ? station : "Cider Radio";
        }
        if (artist == null || artist.isBlank()) {
            return title;
        }
        return title + " — " + artist;
    }
}
