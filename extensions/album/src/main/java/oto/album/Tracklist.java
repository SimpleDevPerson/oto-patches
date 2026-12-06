package oto.album;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

final class Tracklist {
    private static final Pattern SPACES = Pattern.compile("[\\p{Z}\\s]+");

    private Tracklist() {}

    static String normalize(String value) {
        if (value == null) return "";
        String text = Normalizer.normalize(value, Normalizer.Form.NFKC).replace('’', '\'');
        return SPACES.matcher(text).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
    }

    static final class Credit {
        final String title;
        final String artist;

        Credit(String title, String artist) {
            this.title = normalize(title);
            this.artist = normalize(artist);
        }

        boolean valid() { return !title.isEmpty() && !artist.isEmpty(); }

        @Override public boolean equals(Object other) {
            if (!(other instanceof Credit)) return false;
            Credit credit = (Credit) other;
            return title.equals(credit.title) && artist.equals(credit.artist);
        }

        @Override public int hashCode() { return Objects.hash(title, artist); }
    }

    static final class CatalogTrack {
        final String title;
        final String artist;
        final int disc;
        final int number;
        final long duration;

        CatalogTrack(String title, String artist, int number, long duration) {
            this(title, artist, 0, number, duration);
        }

        CatalogTrack(String title, String artist, int disc, int number, long duration) {
            this.title = title;
            this.artist = artist;
            this.disc = disc;
            this.number = number;
            this.duration = duration;
        }
    }

    static final class LocalTrack {
        final long id;
        final Credit credit;
        final int disc;
        final int number;
        final long duration;

        LocalTrack(long id, String title, String artist, int disc, int number, long duration) {
            this.id = id;
            this.credit = new Credit(title, artist);
            this.disc = disc;
            this.number = number;
            this.duration = duration;
        }
    }

    static final class Addition {
        final int before;
        final CatalogTrack track;
        final LocalTrack local;

        Addition(int before, CatalogTrack track, LocalTrack local) {
            this.before = before;
            this.track = track;
            this.local = local;
        }
    }

    static List<Addition> additions(List<CatalogTrack> catalog, List<LocalTrack> album, List<LocalTrack> library) {
        Map<Credit, List<LocalTrack>> albumByCredit = index(album);
        Map<Long, Integer> albumPositions = new HashMap<>();
        Set<Long> albumIds = new HashSet<>();
        for (int i = 0; i < album.size(); i++) {
            albumPositions.putIfAbsent(album.get(i).id, i);
            albumIds.add(album.get(i).id);
        }

        Set<Long> used = new HashSet<>();
        LocalTrack[] anchors = new LocalTrack[catalog.size()];
        int overlap = 0;
        boolean singleDisc = album.stream().noneMatch(entry -> entry.disc > 1);
        for (int i = 0; i < catalog.size(); i++) {
            CatalogTrack track = catalog.get(i);
            LocalTrack local = choose(albumByCredit.get(new Credit(track.title, track.artist)), track, used, true);
            // Some local album tags omit guest artists. A unique title at the same disc/track position
            // can identify an existing album row, but never substitute an unrelated file from the library.
            if (local == null && singleDisc) {
                local = sameAlbumPosition(catalog, album, track, used);
            }
            if (local == null) continue;
            used.add(local.id);
            anchors[i] = local;
            overlap++;
        }
        if (overlap == 0) return List.of();

        Map<Credit, List<LocalTrack>> libraryByCredit = index(library);
        used.addAll(albumIds);
        LocalTrack[] files = new LocalTrack[catalog.size()];
        for (int i = 0; i < catalog.size(); i++) {
            if (anchors[i] != null) continue;
            CatalogTrack track = catalog.get(i);
            LocalTrack local = choose(libraryByCredit.get(new Credit(track.title, track.artist)), track, used, false);
            files[i] = local;
            if (local != null) used.add(local.id);
        }
        boolean descending = trackOrderDescending(album, anchors, albumPositions);
        ArrayList<Addition> additions = new ArrayList<>();
        int before = album.size();
        for (int step = catalog.size() - 1; step >= 0; step--) {
            int i = descending ? catalog.size() - 1 - step : step;
            LocalTrack anchor = anchors[i];
            if (anchor != null) {
                before = albumPositions.get(anchor.id);
                continue;
            }
            additions.add(new Addition(before, catalog.get(i), files[i]));
        }
        java.util.Collections.reverse(additions);
        return additions;
    }

    private static Map<Credit, List<LocalTrack>> index(List<LocalTrack> tracks) {
        Map<Credit, List<LocalTrack>> result = new HashMap<>();
        for (LocalTrack track : tracks) {
            if (track.credit.valid()) result.computeIfAbsent(track.credit, key -> new ArrayList<>()).add(track);
        }
        return result;
    }

    private static LocalTrack sameAlbumPosition(List<CatalogTrack> catalog, List<LocalTrack> album,
            CatalogTrack track, Set<Long> used) {
        String title = normalize(track.title);
        if (catalog.stream().filter(entry -> normalize(entry.title).equals(title)).count() != 1) return null;
        for (LocalTrack local : album) {
            if (local.number == track.number && local.credit.title.equals(title) && !used.contains(local.id)) return local;
        }
        return null;
    }

    private static LocalTrack choose(List<LocalTrack> candidates, CatalogTrack track, Set<Long> used, boolean inAlbum) {
        if (candidates == null) return null;
        LocalTrack best = null;
        long bestDistance = Long.MAX_VALUE;
        for (LocalTrack candidate : candidates) {
            if (used.contains(candidate.id)) continue;
            long distance = track.duration > 0 && candidate.duration > 0
                    ? Math.abs(track.duration - candidate.duration) : Long.MAX_VALUE / 2;
            if (inAlbum && discMatches(candidate.disc, track.disc) && candidate.number == track.number) distance = -1;
            if (distance < bestDistance || (distance == bestDistance && best != null && candidate.id < best.id)) {
                best = candidate;
                bestDistance = distance;
            }
        }
        return best;
    }

    private static boolean discMatches(int local, int catalog) {
        return Math.max(1, local) == Math.max(1, catalog);
    }

    private static boolean trackOrderDescending(List<LocalTrack> album, LocalTrack[] anchors, Map<Long, Integer> positions) {
        int previous = Integer.MAX_VALUE;
        int count = 0;
        for (LocalTrack anchor : anchors) {
            if (anchor == null) continue;
            int index = positions.get(anchor.id);
            if (index >= previous) return false;
            previous = index;
            count++;
        }
        if (count > 1) return true;
        LocalTrack first = album.get(0);
        LocalTrack last = album.get(album.size() - 1);
        return first.disc > last.disc || (first.disc == last.disc && first.number > last.number);
    }
}
