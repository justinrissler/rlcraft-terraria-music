package com.justinrissler.terramusic.tracks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

/**
 * The tracks a slot can play. Immutable.
 *
 * <p>The {@link #id} is built from the track keys, so two slots with the same tracks share an id. The
 * engine keys its voices by playlist id, which means moving between two slots that play the same music
 * doesn't crossfade (the way Terraria keys fades by track rather than by biome).
 */
public final class Playlist {

    public final String id;
    public final List<Track> tracks;

    public Playlist(List<Track> tracks) {
        this.tracks = Collections.unmodifiableList(new ArrayList<>(tracks));
        this.id = tracks.stream().map(t -> t.key).sorted().collect(Collectors.joining("+"));
    }

    public boolean isEmpty() {
        return tracks.isEmpty();
    }

    /** A uniformly random track; the same track may come up again, as in Terraria. */
    public Track pick(Random random) {
        return tracks.get(random.nextInt(tracks.size()));
    }

    @Override
    public String toString() {
        return id;
    }
}
