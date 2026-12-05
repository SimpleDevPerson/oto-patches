package oto.lastfm;

import android.app.Service;
import android.os.Handler;
import android.os.SystemClock;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Objects;

public final class Playback {
    private static Playback active;
    private final Service service;
    private final Handler handler;
    private final LastFm manager;
    private final Listening listening = new Listening();
    private final Method song;
    private final Method position;
    private final Method playing;
    private final Field reason;
    private final Runnable tick = this::tick;
    private String trackPath;
    private String accountId;
    private boolean closed;

    public static void attach(Service service) {
        try {
            Playback playback = new Playback(service);
            synchronized (Playback.class) { active = playback; }
            playback.handler.post(playback.tick);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // A service that has not finished starting does not supply playback data.
        }
    }

    public static void detach(Service service) {
        Playback playback = find(service);
        if (playback == null) return;
        synchronized (Playback.class) { if (active == playback) active = null; }
        synchronized (playback) {
            playback.closed = true;
            playback.handler.removeCallbacks(playback.tick);
        }
    }

    public static void event(Service service, String action) {
        if (!"com.piyush.music.metachanged".equals(action) && !"com.piyush.music.playstatechanged".equals(action)) return;
        Playback playback = find(service);
        if (playback == null) return;
        try {
            boolean newPlay = false;
            if ("com.piyush.music.metachanged".equals(action)) {
                String cause = ((Enum<?>) playback.reason.get(service)).name();
                newPlay = !cause.equals("UNKNOWN") && !cause.equals("RESTORE");
            }
            playback.observe(newPlay);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // The player can be changing engines while a callback arrives.
        }
    }

    public static void seek(Service service) {
        Playback playback = find(service);
        if (playback != null) {
            synchronized (playback) { playback.listening.discontinuity(); }
        }
    }

    private static synchronized Playback find(Service service) {
        return active != null && active.service == service ? active : null;
    }

    private Playback(Service service) throws ReflectiveOperationException {
        this.service = service;
        Class<?> type = service.getClass();
        song = type.getMethod("a\u030b");
        position = type.getMethod("a\u0310");
        playing = type.getMethod("a\u0314");
        reason = type.getField("a\u0332");
        handler = (Handler) type.getField("a\u0330").get(service);
        manager = LastFm.get(service);
    }

    private void tick() {
        try {
            observe(false);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Native state can change between the metadata and position reads.
        }
        synchronized (this) {
            if (!closed) handler.postDelayed(tick, 500);
        }
    }

    private synchronized void observe(boolean newPlay) throws ReflectiveOperationException {
        if (closed) return;
        LastFm.Account account = manager.account;
        String currentAccount = account.linked() && account.enabled ? account.id() : null;
        if (currentAccount == null) {
            if (accountId != null) listening.start(null);
            accountId = trackPath = null;
            return;
        }
        Object current = song.invoke(service);
        if (current == null) return;
        Class<?> type = current.getClass();
        String path = (String) type.getMethod("getPath").invoke(current);
        if (newPlay || !Objects.equals(path, trackPath) || !currentAccount.equals(accountId)) {
            Listening.Track track = new Listening.Track((String) type.getMethod("getArtistName").invoke(current),
                    (String) type.getMethod("getTitle").invoke(current),
                    (String) type.getMethod("getAlbumName").invoke(current),
                    (String) type.getMethod("getAlbumArtist").invoke(current),
                    (long) type.getMethod("getDuration").invoke(current));
            listening.start(track);
            accountId = currentAccount;
            trackPath = path;
        }
        Listening.Play qualified = listening.sample(SystemClock.elapsedRealtime(), System.currentTimeMillis(),
                (int) position.invoke(service), (boolean) playing.invoke(service));
        if (qualified != null) manager.enqueue(accountId, qualified);
    }
}
