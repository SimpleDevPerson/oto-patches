package oto.lastfm;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

final class LastFm {
    static final class Account {
        final String apiKey;
        final String secret;
        final String user;
        final String session;
        final boolean enabled;

        Account(String apiKey, String secret, String user, String session, boolean enabled) {
            this.apiKey = apiKey;
            this.secret = secret;
            this.user = user;
            this.session = session;
            this.enabled = enabled;
        }

        boolean linked() { return !session.isEmpty() && !user.isEmpty(); }

        String id() {
            return LastFmClient.hash("SHA-256", apiKey.toLowerCase(Locale.ROOT) + "\n" + user.toLowerCase(Locale.ROOT));
        }

        LastFmClient client() throws Exception {
            return new LastFmClient(new URL("https://ws.audioscrobbler.com/2.0/"), apiKey, secret);
        }
    }

    private static LastFm instance;
    final ScheduledExecutorService database = Executors.newSingleThreadScheduledExecutor();
    final ScheduledExecutorService network = Executors.newSingleThreadScheduledExecutor();
    private final AndroidStore store;
    volatile Account account = new Account("", "", "", "", false);
    private ScheduledFuture<?> delivery;
    private long retry = 15;

    static synchronized LastFm get(Context context) {
        if (instance == null) instance = new LastFm(context.getApplicationContext());
        return instance;
    }

    private LastFm(Context context) {
        store = new AndroidStore(context);
        database.execute(() -> {
            try {
                JSONObject saved = store.load();
                account = new Account(saved.optString("apiKey"), saved.optString("secret"),
                        saved.optString("user"), saved.optString("session"), saved.optBoolean("enabled"));
            } catch (Exception ignored) {
                // Reconnecting replaces credentials that can no longer be decrypted.
            }
            kick();
        });
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        if (manager != null) {
            try {
                manager.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                    @Override public void onAvailable(Network available) { kick(); }
                });
            } catch (RuntimeException ignored) {
                // Scheduled delivery also covers network changes.
            }
        }
    }

    void save(Account next) throws Exception {
        JSONObject data = new JSONObject();
        data.put("apiKey", next.apiKey);
        data.put("secret", next.secret);
        data.put("user", next.user);
        data.put("session", next.session);
        data.put("enabled", next.enabled);
        store.save(data);
        account = next;
        kick();
    }

    void enqueue(String accountId, Listening.Play play) {
        database.execute(() -> persist(accountId, play));
    }

    private void persist(String accountId, Listening.Play play) {
        try {
            store.add(accountId, play);
            kick();
        } catch (android.database.sqlite.SQLiteException ignored) {
            database.schedule(() -> persist(accountId, play), 15, TimeUnit.SECONDS);
        }
    }

    synchronized void kick() { schedule(0); }

    private synchronized void schedule(long seconds) {
        if (delivery != null) delivery.cancel(false);
        delivery = network.schedule(this::deliver, seconds, TimeUnit.SECONDS);
    }

    private void deliver() {
        Account active = account;
        if (!active.linked() || !active.enabled) return;
        try {
            if (store.first(active.id()) == null) {
                retry = 15;
                return;
            }
            LastFmClient client = active.client();
            DeliveryQueue.Result result = new DeliveryQueue(store).sendFirst(active.id(), play ->
                    active == account ? client.scrobble(active.session, play) : DeliveryQueue.Result.RETRY);
            if (account != active) return;
            if (result == DeliveryQueue.Result.REAUTHENTICATE) {
                database.execute(() -> {
                    try {
                        if (account == active) save(new Account(active.apiKey, active.secret, active.user, "", false));
                    } catch (Exception ignored) {
                        schedule(60);
                    }
                });
                return;
            }
            if (result != DeliveryQueue.Result.RETRY) {
                retry = 15;
                schedule(1);
                return;
            }
        } catch (Exception ignored) {
            // Credentials and response bodies are never written to logs.
        }
        schedule(retry);
        retry = Math.min(3600, retry * 2);
    }
}
