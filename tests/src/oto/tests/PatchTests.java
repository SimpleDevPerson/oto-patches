package oto.tests;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import oto.lastfm.DeliveryQueue;
import oto.lastfm.LastFmClient;
import oto.lastfm.Listening;
import oto.queue.QueueOrder;

public final class PatchTests {
    private static int assertions;
    private static final long SHUFFLE = QueueOrder.SHUFFLE;
    private static final long MANUAL = QueueOrder.MANUAL_ENTRY;
    private static final long START = 1_800_000_000_000L;
    private static final Listening.Track TRACK = new Listening.Track("Björk & friends", "A+B", "Album", "Artista", 60_000);

    public static void main(String[] args) throws Exception {
        priorityQueue();
        listening();
        lastFm();
        System.out.println("PASS: " + assertions + " checks (queue order, playback time, Last.fm HTTP/auth/outbox)");
    }

    private static void priorityQueue() {
        long a = SHUFFLE | 1, b = SHUFFLE | 2, c = SHUFFLE | 3, d = SHUFFLE | 4;
        long x = MANUAL | 5, y = MANUAL | 6, z = MANUAL | 7;
        ArrayList<Long> playing = new ArrayList<>(List.of(a, b, c, d));
        long preload = playing.get(1);
        add(playing, 0, -1, x, y);
        eq(List.of(a, x, y, b, c, d), playing);
        eq(1, next(playing, 0, "NONE", true));
        eq(2, next(playing, 1, "NONE", true));
        eq(b, preload);
        eq(false, Objects.equals(preload, playing.get(1)));
        add(playing, 2, -1, z);
        eq(List.of(a, x, y, z, b, c, d), playing);
        eq(3, next(playing, 2, "NONE", false));
        eq(4, next(playing, 3, "NONE", false));
        eq(b, playing.get(4));
        add(playing, 0, 1, MANUAL | 8);
        eq(MANUAL | 8, playing.get(1));
        playing.add(2, playing.remove(4));
        playing.remove(x);
        eq(List.of(a, MANUAL | 8, z, y, b, c, d), playing);
        eq(d, playing.get(playing.size() - 1));
        eq(c, playing.get(playing.size() - 2));
        eq(playing.size() - 1, next(playing, playing.size() - 1, "NONE", false));
        eq(0, next(playing, playing.size() - 1, "ALL", false));
        eq(-1, next(playing, 0, "THIS", false));
        eq(1, next(playing, 0, "THIS", true));
        playing.set(1, playing.get(1) | QueueOrder.PLAYED);
        playing.set(2, playing.get(2) | QueueOrder.PLAYED);
        playing.set(3, playing.get(3) | QueueOrder.PLAYED);
        eq(4, next(playing, 0, "ALL", false));
        eq(4, next(playing, 3, "NONE", false));
        eq(0, next(playing, 6, "ALL", false));
        eq(false, QueueOrder.pending(-1));
        eq(false, QueueOrder.scoped(-1));
        eq(42L, QueueOrder.storeTrackId(42L, 3L));
        eq(-5L, QueueOrder.storeTrackId(-5L, y));
        long tagged = QueueOrder.storeTrackId(42L, y);
        eq(42L, QueueOrder.restoreTrackId(tagged));
        eq(MANUAL | 9, QueueOrder.restoreOccurrenceId(tagged, 9));
        eq(MANUAL | 10, QueueOrder.restoreOccurrenceId(tagged, 10));
        eq(MANUAL | QueueOrder.PLAYED | 10,
                QueueOrder.restoreOccurrenceId(QueueOrder.storeTrackId(42L, y | QueueOrder.PLAYED), 10));
        eq(SHUFFLE | 11, QueueOrder.restoreOccurrenceId(QueueOrder.storeTrackId(42L, a), 11));
    }

    private static int next(List<Long> playing, int position, String repeat, boolean manual) {
        return QueueOrder.next(playing, Long::longValue, position, repeat, manual);
    }

    private static void add(ArrayList<Long> playing, int position, int requested, Long... songs) {
        playing.addAll(QueueOrder.insert(playing, Long::longValue, position, requested), List.of(songs));
    }

    private static void listening() {
        Listening listening = new Listening();
        listening.start(new Listening.Track("Artist", "Short", "Album", null, 30_000));
        eq(null, sample(listening, 0, 0, true));
        eq(null, sample(listening, 25_000, 25_000, true));
        listening.start(TRACK);
        eq(null, sample(listening, 0, 0, true));
        eq(null, sample(listening, 10_000, 10_000, false));
        eq(null, sample(listening, 55_000, 10_000, false));
        eq(null, sample(listening, 56_000, 10_000, true));
        listening.discontinuity();
        eq(null, sample(listening, 56_010, 38_000, true));
        eq(null, sample(listening, 76_009, 57_999, true));
        Listening.Play first = sample(listening, 76_010, 58_000, true);
        eq(START / 1000, first.timestamp);
        eq(null, sample(listening, 77_000, 59_000, true));
        listening.start(TRACK);
        eq(null, sample(listening, 78_000, 0, true));
        eq(START / 1000 + 78, sample(listening, 108_000, 30_000, true).timestamp);
        listening.start(new Listening.Track("Artist", "Long", null, null, 700_000));
        sample(listening, 0, 0, true);
        eq(null, sample(listening, 239_999, 239_999, true));
        eq(START / 1000, sample(listening, 240_000, 240_000, true).timestamp);
        listening.start(TRACK);
        sample(listening, 0, 10_000, true);
        eq(null, sample(listening, 500, 48_000, true));
        eq(null, sample(listening, 10_500, 58_000, true));
    }

    private static Listening.Play sample(Listening listening, long now, long position, boolean playing) {
        return listening.sample(now, START + now, position, playing);
    }

    private static void lastFm() throws Exception {
        AtomicInteger posts = new AtomicInteger();
        AtomicReference<Throwable> serverError = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/2.0/", exchange -> {
            try {
                reply(exchange, posts);
            } catch (Throwable error) {
                serverError.set(error);
                respond(exchange, 500, "<lfm status=\"failed\"><error code=\"16\"/></lfm>");
            } finally {
                exchange.close();
            }
        });
        server.start();
        Path file = Files.createTempFile("oto-outbox", ".bin");
        try {
            LastFmClient client = new LastFmClient(new URL("http://127.0.0.1:" + server.getAddress().getPort() + "/2.0/"),
                    "fake-key", "fake-secret");
            eq("token-test", client.token());
            LastFmClient.Session session = client.session("token-test");
            eq("test-user", session.name);
            eq("test-session", session.key);
            Listening.Play play = new Listening.Play(TRACK, START / 1000);
            FileStore store = new FileStore(file);
            store.write(new DeliveryQueue.Entry("1", "account-a", play));
            eq(DeliveryQueue.Result.SENT, new DeliveryQueue(store).sendFirst("account-b", candidate ->
                    client.scrobble(session.key, candidate)));
            eq(0, posts.get());
            eq(DeliveryQueue.Result.RETRY, new DeliveryQueue(store).sendFirst("account-a",
                    candidate -> client.scrobble(session.key, candidate)));
            store = new FileStore(file);
            eq("A+B", store.first("account-a").play.track.title);
            eq(DeliveryQueue.Result.RETRY, new DeliveryQueue(store).sendFirst("account-a",
                    candidate -> client.scrobble(session.key, candidate)));
            eq(DeliveryQueue.Result.REAUTHENTICATE, new DeliveryQueue(store).sendFirst("account-a",
                    candidate -> client.scrobble(session.key, candidate)));
            eq(START / 1000, store.first("account-a").play.timestamp);
            eq(DeliveryQueue.Result.SENT, new DeliveryQueue(store).sendFirst("account-a",
                    candidate -> client.scrobble(session.key, candidate)));
            eq(null, new FileStore(file).first("account-a"));
            store.write(new DeliveryQueue.Entry("2", "account-a", play));
            eq(DeliveryQueue.Result.DISCARDED, new DeliveryQueue(store).sendFirst("account-a",
                    candidate -> client.scrobble(session.key, candidate)));
            eq(null, store.first("account-a"));
            eq(5, posts.get());
            eq(null, serverError.get());
        } finally {
            server.stop(0);
            Files.deleteIfExists(file);
        }
    }

    private static void reply(HttpExchange exchange, AtomicInteger posts) throws IOException {
        boolean post = "POST".equals(exchange.getRequestMethod());
        String encoded = post ? new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)
                : exchange.getRequestURI().getRawQuery();
        Map<String, String> fields = new TreeMap<>();
        for (String part : encoded.split("&")) {
            String[] pair = part.split("=", 2);
            fields.put(pair[0], URLDecoder.decode(pair[1], StandardCharsets.UTF_8));
        }
        String signature = fields.remove("api_sig");
        if (!LastFmClient.signature(fields, "fake-secret").equals(signature)) throw new AssertionError("Invalid API signature");
        String method = fields.get("method");
        if ("auth.getToken".equals(method)) {
            if (post) throw new AssertionError("Expected GET");
            respond(exchange, 200, "<lfm status=\"ok\"><token>token-test</token></lfm>");
        } else if ("auth.getSession".equals(method)) {
            if (post || !"token-test".equals(fields.get("token"))) throw new AssertionError("Token exchange");
            respond(exchange, 200, "<lfm status=\"ok\"><session><name>test-user</name><key>test-session</key></session></lfm>");
        } else {
            if (!post || !"track.scrobble".equals(method) || !"test-session".equals(fields.get("sk"))
                    || !"Björk & friends".equals(fields.get("artist")) || !"A+B".equals(fields.get("track"))
                    || !Long.toString(START / 1000).equals(fields.get("timestamp"))) throw new AssertionError("Scrobble payload");
            switch (posts.incrementAndGet()) {
                case 1: respond(exchange, 503, ""); break;
                case 2: respond(exchange, 200, "<lfm status=\"failed\"><error code=\"16\"/></lfm>"); break;
                case 3: respond(exchange, 403, "<lfm status=\"failed\"><error code=\"9\"/></lfm>"); break;
                case 4: respond(exchange, 200, "<lfm status=\"ok\"><scrobbles accepted=\"1\" ignored=\"0\"/></lfm>"); break;
                default: respond(exchange, 200, "<lfm status=\"ok\"><scrobbles accepted=\"0\" ignored=\"1\"/></lfm>");
            }
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, response.length);
        exchange.getResponseBody().write(response);
    }

    private static final class FileStore implements DeliveryQueue.Store {
        private final Path file;

        FileStore(Path file) { this.file = file; }

        void write(DeliveryQueue.Entry entry) throws IOException {
            try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(file))) {
                out.writeUTF(entry.id);
                out.writeUTF(entry.account);
                out.writeUTF(entry.play.track.artist);
                out.writeUTF(entry.play.track.title);
                out.writeUTF(entry.play.track.album);
                out.writeUTF(entry.play.track.albumArtist);
                out.writeLong(entry.play.track.duration);
                out.writeLong(entry.play.timestamp);
            }
        }

        @Override public DeliveryQueue.Entry first(String account) {
            try {
                if (Files.size(file) == 0) return null;
                try (DataInputStream in = new DataInputStream(Files.newInputStream(file))) {
                    String id = in.readUTF();
                    String savedAccount = in.readUTF();
                    if (!account.equals(savedAccount)) return null;
                    Listening.Track track = new Listening.Track(in.readUTF(), in.readUTF(), in.readUTF(), in.readUTF(), in.readLong());
                    return new DeliveryQueue.Entry(id, account, new Listening.Play(track, in.readLong()));
                }
            } catch (IOException error) {
                throw new AssertionError(error);
            }
        }

        @Override public void remove(String id) {
            try {
                Files.write(file, new byte[0]);
            } catch (IOException error) {
                throw new AssertionError(error);
            }
        }
    }

    private static void eq(Object expected, Object actual) {
        assertions++;
        if (!Objects.equals(expected, actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
