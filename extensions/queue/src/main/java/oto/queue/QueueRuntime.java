package oto.queue;

import android.app.Service;
import android.media.MediaPlayer;
import android.os.Handler;
import android.view.View;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class QueueRuntime {
    private static volatile Service service;
    private static final ThreadLocal<Boolean> explicitShuffle = new ThreadLocal<>();
    private static final ThreadLocal<Selection> selection = new ThreadLocal<>();
    private static final Map<MediaPlayer, Long> systemPlayers = new WeakHashMap<>();
    private static final AtomicLong handoff = new AtomicLong(-1);
    private static final long UNKNOWN_HANDOFF = -2;
    private static volatile long prepared = -1;

    private static final class ShuffleAllSongs extends ArrayList<Object> {
        ShuffleAllSongs(ArrayList<Object> songs) { super(songs); }
    }

    private static final class Selection {
        final Object queue;
        final long previous;

        Selection(Object queue, long previous) {
            this.queue = queue;
            this.previous = previous;
        }
    }

    private QueueRuntime() {}

    public static void attach(Service current) { service = current; }

    public static void detach(Service current) {
        if (service == current) {
            service = null;
            prepared = -1;
            handoff.set(-1);
        }
    }

    public static void explicitShuffle() { explicitShuffle.set(true); }

    public static ArrayList<Object> tagShortcut(ArrayList<Object> songs) { return new ShuffleAllSongs(songs); }

    public static void shortcutShuffle(List<?> songs) {
        if (songs instanceof ShuffleAllSongs) explicitShuffle();
    }

    public static void start(Object state) {
        boolean explicit = Boolean.TRUE.equals(explicitShuffle.get());
        explicitShuffle.remove();
        if (!explicit) return;
        ArrayList<Object> playing = rows(state);
        ArrayList<Object> original = original(state);
        IdentityHashMap<Object, Object> marked = new IdentityHashMap<>();
        for (int i = 0; i < original.size(); i++) {
            Object row = original.get(i);
            Object tagged = withId(row, id(row) | QueueOrder.SHUFFLE);
            marked.put(row, tagged);
            original.set(i, tagged);
        }
        for (int i = 0; i < playing.size(); i++) playing.set(i, marked.get(playing.get(i)));
        prepared = -1;
        handoff.set(-1);
    }

    public static int insert(Object state, List<Object> batch, int requested) {
        ArrayList<Object> playing = rows(state);
        if (!scoped(state, playing)) return requested;
        for (int i = 0; i < batch.size(); i++) {
            Object row = batch.get(i);
            batch.set(i, withId(row, id(row) | QueueOrder.MANUAL_ENTRY));
        }
        return QueueOrder.insert(playing, QueueRuntime::id, index(state), requested);
    }

    public static int next(Object helper, boolean manual) {
        Object state = get(helper, "a\u0305");
        synchronized (state) {
            ArrayList<Object> list = rows(state);
            return scoped(state, list) ? QueueOrder.next(list, QueueRuntime::id, index(state),
                    name(get(state, "a\u0307")), manual) : -1;
        }
    }

    public static int terminal(Object state) {
        synchronized (state) {
            List<Object> list = rows(state);
            return scoped(state, list) ? (QueueOrder.following(list, QueueRuntime::id, index(state)) < 0 ? 1 : 0) : -1;
        }
    }

    public static void removePendingNext(Handler handler, int message, Service owner, Object reason) {
        Object state = state(owner);
        synchronized (state) {
            if (scoped(state, rows(state)) && "MANUAL_NEXT".equals(name(reason))) return;
        }
        handler.removeMessages(message);
    }

    public static int resolveNext(Service owner, int requested, Object reason) {
        String cause = name(reason);
        if (!"MANUAL_NEXT".equals(cause) && !"AUTOPLAY".equals(cause)) return requested;
        Object helper = invoke(owner, "a\u030e");
        Object state = get(helper, "a\u0305");
        synchronized (state) {
            if (!scoped(state, rows(state))) return requested;
            return nativeNext(helper, "MANUAL_NEXT".equals(cause));
        }
    }

    public static void beginSelection(Object state) {
        ArrayList<Object> rows = rows(state);
        if (scoped(state, rows)) {
            selection.set(new Selection(state, itemId(rows, index(state))));
        } else {
            selection.remove();
        }
    }

    public static void settleSelection(boolean accepted) {
        Selection before = selection.get();
        selection.remove();
        if (before == null) return;
        Object state = before.queue;
        Object snapshot;
        synchronized (state) {
            List<Object> list = rows(state);
            if (accepted) {
                if (!consume(state)) return;
            } else {
                if (before.previous == -1) return;
                int previousIndex = -1;
                for (int i = 0; i < list.size(); i++) {
                    if (id(list.get(i)) == before.previous) {
                        previousIndex = i;
                        break;
                    }
                }
                if (previousIndex < 0) return;
                set(state, "a\u0305", previousIndex);
            }
            snapshot = invoke(state, "a\u0300");
        }
        invoke(state, "a\u0302", new Class<?>[]{snapshot.getClass()}, snapshot);
    }

    public static boolean consume(Object state) {
        List<Object> list = rows(state);
        int position = index(state);
        long current = itemId(list, position);
        if (!scoped(state, list) || !QueueOrder.pending(current)) return false;
        Object row = list.get(position);
        Object played = withId(row, current | QueueOrder.PLAYED);
        list.set(position, played);
        List<Object> source = original(state);
        int sourceIndex = source.indexOf(row);
        if (sourceIndex >= 0) source.set(sourceIndex, played);
        return true;
    }

    public static void recordPreload(Service owner, int target, Object targetSong) {
        Object state = state(owner);
        synchronized (state) {
            List<Object> list = rows(state);
            prepared = scoped(state, list) && target >= 0 && target < list.size()
                    && targetSong == song(list.get(target)) ? id(list.get(target)) : -1;
        }
    }

    public static void systemPrepared(MediaPlayer pending) {
        synchronized (systemPlayers) {
            systemPlayers.put(pending, prepared != -1 ? prepared : UNKNOWN_HANDOFF);
        }
    }

    public static void systemHandoff(MediaPlayer active) {
        synchronized (systemPlayers) {
            Long occurrence = systemPlayers.remove(active);
            handoff.set(occurrence == null ? UNKNOWN_HANDOFF : occurrence);
        }
    }

    public static void nativeHandoff(Object armedSong) {
        handoff.set(armedOccurrence(armedSong));
    }

    public static boolean recoverStalePreload(Service owner) {
        long playingOccurrence = handoff.getAndSet(-1);
        if (playingOccurrence == -1) playingOccurrence = prepared;
        Object helper = invoke(owner, "a\u030e");
        Object state = get(helper, "a\u0305");
        synchronized (state) {
            List<Object> list = rows(state);
            if (!scoped(state, list)) return false;
            int next = nativeNext(helper, false);
            if ("NONE".equals(name(get(state, "a\u0307"))) && terminal(state) == 1) return false;
            if (itemId(list, next) == playingOccurrence) {
                // A manual edit can move the armed occurrence without changing its identity.
                set(owner, "a\u0313", next);
                return false;
            }
        }
        invoke(owner, "a\u0323", new Class<?>[]{boolean.class}, false);
        return true;
    }

    public static boolean allowCrossfade(Object armedSong) {
        long occurrence = armedOccurrence(armedSong);
        if (occurrence == UNKNOWN_HANDOFF) return false;
        handoff.set(occurrence);
        return true;
    }

    private static long armedOccurrence(Object armedSong) {
        Service owner = service;
        if (owner == null) return -1;
        Object helper = invoke(owner, "a\u030e");
        Object state = get(helper, "a\u0305");
        synchronized (state) {
            List<Object> list = rows(state);
            if (!scoped(state, list)) return -1;
            int next = nativeNext(helper, false);
            return armedSong != null && next >= 0 && next < list.size() && armedSong.equals(song(list.get(next)))
                    ? id(list.get(next)) : UNKNOWN_HANDOFF;
        }
    }

    public static boolean canEdit(int from, int to) {
        Service owner = service;
        if (owner == null) return true;
        Object state = state(owner);
        synchronized (state) {
            List<Object> list = rows(state);
            if (!scoped(state, list)) return true;
            int current = index(state);
            return from > current && to > current
                    && QueueOrder.pending(itemId(list, from)) && QueueOrder.pending(itemId(list, to));
        }
    }

    public static void decorateCurrent(Object holder) {
        Object row = get(holder, "a\u031b");
        if (row != null) decorate(holder, (int) invoke(holder, "a\u0305"));
    }

    public static void decorate(Object holder, int position) {
        Object row = get(holder, "a\u031b");
        long rowId = id(row);
        Service owner = service;
        Object binding = get(holder, "a\u0314");
        View grip = (View) get(binding, "a\u031b");
        if (owner == null || !QueueOrder.scoped(rowId)) {
            grip.setVisibility(View.VISIBLE);
            return;
        }
        Object state = state(owner);
        boolean pending;
        boolean active;
        synchronized (state) {
            List<Object> list = rows(state);
            active = scoped(state, list);
            pending = active && position > index(state) && itemId(list, position) == rowId;
        }
        boolean manual = QueueOrder.pending(rowId);
        grip.setVisibility(!active || (pending && manual) ? View.VISIBLE : View.INVISIBLE);
        Object track = song(row);
        CharSequence artist = (CharSequence) invoke(track, "getDisplayArtistName");
        String label = manual ? "Coda" : "Canzoni successive";
        CharSequence subtitle = pending && !QueueOrder.consumed(rowId) ? label + " · " + artist : artist;
        Object title = get(binding, "a\u0321");
        invoke(title, "a\u0312", new Class<?>[]{CharSequence.class, CharSequence.class, String.class},
                invoke(track, "getTitle"), subtitle, invoke(track, "getReadableDurationString"));
    }

    public static long storeId(Object row) {
        return QueueOrder.storeTrackId((long) invoke(song(row), "getId"), id(row));
    }

    public static ArrayList<Object> restore(List<? extends Number> stored, Map<?, ?> songs, AtomicLong sequence) {
        ArrayList<Object> rows = new ArrayList<>(stored.size());
        for (Number entry : stored) {
            long encoded = entry.longValue();
            Object song = songs.get(encoded);
            if (song != null) {
                rows.add(newRow(song, sequence.incrementAndGet()));
            } else if (QueueOrder.scoped(encoded)) {
                song = songs.get(QueueOrder.restoreTrackId(encoded));
                if (song != null) rows.add(newRow(song, QueueOrder.restoreOccurrenceId(encoded, sequence.incrementAndGet())));
            }
        }
        return rows;
    }

    public static void relink(Object state) {
        List<Object> playing = rows(state);
        if (!scoped(state, playing)) return;
        Map<Long, ArrayDeque<Object>> occurrences = new HashMap<>();
        for (Object row : playing) occurrences.computeIfAbsent(storeId(row), key -> new ArrayDeque<>()).add(row);
        List<Object> original = original(state);
        for (int i = 0; i < original.size(); i++) {
            ArrayDeque<Object> matches = occurrences.get(storeId(original.get(i)));
            if (matches != null && !matches.isEmpty()) original.set(i, matches.remove());
        }
    }

    public static void leaveScope(Service owner) {
        Object state = state(owner);
        synchronized (state) {
            List<Object> playing = rows(state);
            if (!scoped(state, playing)) return;
            IdentityHashMap<Object, Object> plain = new IdentityHashMap<>();
            List<Object> original = original(state);
            for (int i = 0; i < playing.size(); i++) {
                Object row = playing.get(i);
                Object untagged = withId(row, id(row) & ~QueueOrder.TAGS);
                plain.put(row, untagged);
                playing.set(i, untagged);
            }
            for (int i = 0; i < original.size(); i++) {
                Object row = original.get(i);
                Object untagged = plain.get(row);
                original.set(i, untagged != null ? untagged : withId(row, id(row) & ~QueueOrder.TAGS));
            }
            prepared = -1;
        }
    }

    private static int nativeNext(Object helper, boolean manual) {
        return (int) invoke(helper, "a\u0316", new Class<?>[]{boolean.class}, manual);
    }

    private static Object state(Service owner) { return get(invoke(owner, "a\u030e"), "a\u0305"); }

    @SuppressWarnings("unchecked")
    private static ArrayList<Object> rows(Object state) { return (ArrayList<Object>) get(state, "a\u0303"); }

    @SuppressWarnings("unchecked")
    private static ArrayList<Object> original(Object state) { return (ArrayList<Object>) get(state, "a\u0304"); }

    private static int index(Object state) { return (int) get(state, "a\u0305"); }

    private static boolean scoped(Object state, List<Object> list) {
        return !list.isEmpty() && QueueOrder.scoped(id(list.get(0))) && "SHUFFLE".equals(name(get(state, "a\u0306")));
    }

    private static String name(Object value) { return ((Enum<?>) value).name(); }

    private static long itemId(List<Object> list, int index) {
        return index < 0 || index >= list.size() ? -1 : id(list.get(index));
    }

    private static long id(Object row) { return (long) invoke(row, "getUniqueId"); }

    private static Object song(Object row) { return invoke(row, "getSong"); }

    private static Object withId(Object row, long id) { return newRow(song(row), id); }

    private static Object newRow(Object song, long id) {
        try {
            ClassLoader loader = QueueRuntime.class.getClassLoader();
            Class<?> type = Class.forName("com.piyush.music.models.Song", false, loader);
            Class<?> row = Class.forName("com.piyush.music.models.QueueSong", false, loader);
            Constructor<?> constructor = row.getConstructor(type, long.class);
            return constructor.newInstance(song, id);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("QueueSong constructor", error);
        }
    }

    private static Object get(Object target, String name) {
        try {
            return target.getClass().getField(name).get(target);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Queue field " + name, error);
        }
    }

    private static void set(Object target, String name, Object value) {
        try {
            Field field = target.getClass().getField(name);
            field.set(target, value);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Queue field " + name, error);
        }
    }

    private static Object invoke(Object target, String name) { return invoke(target, name, new Class<?>[0]); }

    private static Object invoke(Object target, String name, Class<?>[] types, Object... args) {
        try {
            Method method = target.getClass().getMethod(name, types);
            return method.invoke(target, args);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Queue method " + name, error);
        }
    }
}
