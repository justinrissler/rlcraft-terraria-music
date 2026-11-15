package com.justinrissler.terramusic.tracks;

import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Scans the music folder and gives every .ogg file a short key.
 *
 * <p>Keys come from the file name: the part after the album prefix
 * ({@code scott_lloyd_shelly_-_terraria_soundtrack_volume_2_-_}), without the track number and extension,
 * lowercased, with curly apostrophes straightened. So
 * {@code ..._volume_2_-_04_alternate_day.ogg} becomes {@code alternate_day}. Files that don't follow that
 * pattern just use their name without the extension.
 */
public final class TrackCatalog {

    /** Output format of the mixer; tracks in any other format are skipped. */
    public static final int SAMPLE_RATE = 44100;

    private final Map<String, Track> byKey;

    private TrackCatalog(Map<String, Track> byKey) {
        this.byKey = Collections.unmodifiableMap(byKey);
    }

    public static TrackCatalog empty() {
        return new TrackCatalog(new LinkedHashMap<>());
    }

    public static TrackCatalog scan(File folder, Logger log) {
        Map<String, Track> tracks = new LinkedHashMap<>();
        File[] files = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".ogg"));
        if (files == null) {
            log.warn("Music folder not found: {}", folder.getAbsolutePath());
            return new TrackCatalog(tracks);
        }
        java.util.Arrays.sort(files);
        for (File file : files) {
            String key = keyOf(file.getName());
            try {
                int[] format = readFormat(file);
                if (format[0] < 1 || format[1] != SAMPLE_RATE) {
                    log.warn("Skipping {}: {} channel(s) at {} Hz (only {} Hz is supported)",
                            file.getName(), format[0], format[1], SAMPLE_RATE);
                    continue;
                }
                Track previous = tracks.put(key, new Track(key, file, format[0], format[1], readTotalFrames(file)));
                if (previous != null) {
                    log.warn("Two files share the key '{}': {} replaces {}", key, file.getName(), previous.file.getName());
                }
            } catch (IOException e) {
                log.warn("Skipping {}: {}", file.getName(), e.getMessage());
            }
        }
        return new TrackCatalog(tracks);
    }

    public static String keyOf(String fileName) {
        String name = fileName;
        if (name.toLowerCase(Locale.ROOT).endsWith(".ogg")) {
            name = name.substring(0, name.length() - 4);
        }
        String[] parts = name.split("_-_");
        if (parts.length >= 3) {
            // artist _-_ album _-_ title (the title itself may contain "_-_")
            name = String.join("_-_", java.util.Arrays.copyOfRange(parts, 2, parts.length));
        }
        name = name.replaceFirst("^\\d+_", "");
        return name.toLowerCase(Locale.ROOT).replace('’', '\'').replace('‘', '\'');
    }

    public Track get(String key) {
        return byKey.get(key.toLowerCase(Locale.ROOT).replace('’', '\''));
    }

    public Map<String, Track> all() {
        return byKey;
    }

    public int size() {
        return byKey.size();
    }

    /** Reads channels and sample rate from the Vorbis identification header: {channels, rate}. */
    static int[] readFormat(File file) throws IOException {
        byte[] head = new byte[256];
        int n;
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            n = raf.read(head);
        }
        for (int i = 0; i + 16 <= n; i++) {
            if (head[i] == 1 && head[i + 1] == 'v' && head[i + 2] == 'o' && head[i + 3] == 'r'
                    && head[i + 4] == 'b' && head[i + 5] == 'i' && head[i + 6] == 's') {
                int channels = head[i + 11] & 0xFF;
                int rate = (head[i + 12] & 0xFF) | (head[i + 13] & 0xFF) << 8
                        | (head[i + 14] & 0xFF) << 16 | (head[i + 15] & 0xFF) << 24;
                return new int[]{channels, rate};
            }
        }
        throw new IOException("no Vorbis header");
    }

    /** Length from the granule position of the last Ogg page, or -1. */
    static long readTotalFrames(File file) {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long length = raf.length();
            int size = (int) Math.min(length, 65536);
            byte[] tail = new byte[size];
            raf.seek(length - size);
            raf.readFully(tail);
            for (int i = size - 14; i >= 0; i--) {
                if (tail[i] == 'O' && tail[i + 1] == 'g' && tail[i + 2] == 'g' && tail[i + 3] == 'S') {
                    long granule = 0;
                    for (int b = 7; b >= 0; b--) {
                        granule = (granule << 8) | (tail[i + 6 + b] & 0xFF);
                    }
                    return granule > 0 ? granule : -1;
                }
            }
        } catch (IOException ignored) {
        }
        return -1;
    }
}
