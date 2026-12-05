package oto.queue;

import java.util.List;
import java.util.function.ToLongFunction;

public final class QueueOrder {
    public static final long SHUFFLE = 1L << 61;
    public static final long MANUAL = 1L << 60;
    public static final long MANUAL_ENTRY = SHUFFLE | MANUAL;
    public static final long PLAYED = 1L << 59;
    public static final long TAGS = MANUAL_ENTRY | PLAYED;

    private QueueOrder() {}

    public static boolean scoped(long id) { return (id & SHUFFLE) != 0 && id >= 0; }

    public static boolean consumed(long id) { return scoped(id) && (id & PLAYED) != 0; }

    public static boolean pending(long id) {
        return scoped(id) && (id & MANUAL) != 0 && !consumed(id);
    }

    public static <T> int insert(List<T> playing, ToLongFunction<T> id, int position, int requested) {
        int first = Math.max(0, Math.min(playing.size(), position + 1));
        if (requested != -1) return first;
        int index = first;
        while (index < playing.size() && manualEntry(id.applyAsLong(playing.get(index)))) index++;
        return index;
    }

    private static boolean manualEntry(long id) { return scoped(id) && (id & MANUAL) != 0; }

    public static long restoreTrackId(long storedId) { return storedId & ~TAGS; }

    public static long restoreOccurrenceId(long storedId, long occurrenceId) {
        return scoped(storedId) ? occurrenceId | (storedId & TAGS) : occurrenceId;
    }

    public static long storeTrackId(long trackId, long occurrenceId) {
        return trackId < 0 || !scoped(occurrenceId) ? trackId : trackId | (occurrenceId & TAGS);
    }

    public static <T> int following(List<T> playing, ToLongFunction<T> id, int position) {
        for (int i = Math.max(0, position + 1); i < playing.size(); i++) {
            if (!consumed(id.applyAsLong(playing.get(i)))) return i;
        }
        return -1;
    }

    /** A negative override lets Oto apply its native repeat-one rules. */
    public static <T> int next(List<T> playing, ToLongFunction<T> id, int current, String repeat, boolean manual) {
        if ("THIS".equals(repeat) && !manual) return -1;
        int next = following(playing, id, current);
        if (next >= 0 && pending(id.applyAsLong(playing.get(next)))) return next;
        if ("THIS".equals(repeat)) return -1;
        if (next >= 0) return next;
        if (manual || "ALL".equals(repeat)) return following(playing, id, -1);
        return current;
    }
}
