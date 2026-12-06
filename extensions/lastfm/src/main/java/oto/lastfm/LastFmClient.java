package oto.lastfm;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

public final class LastFmClient {
    public static final class Session {
        public final String name;
        public final String key;

        Session(String name, String key) {
            this.name = name;
            this.key = key;
        }
    }

    public static final class ApiError extends IOException {
        public final int code;

        ApiError(int code) {
            super("Last.fm API error " + code);
            this.code = code;
        }
    }

    private final URL endpoint;
    private final String key;
    private final String secret;

    public LastFmClient(URL endpoint, String key, String secret) {
        this.endpoint = endpoint;
        this.key = key;
        this.secret = secret;
    }

    public String token() throws IOException {
        Response response = request("auth.getToken", new TreeMap<>(), false);
        return required(response.token);
    }

    public Session session(String token) throws IOException {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("token", token);
        Response response = request("auth.getSession", parameters, false);
        return new Session(required(response.name), required(response.key));
    }

    public Session mobileSession(String usernameOrEmail, String password) throws IOException {
        if (!"https".equals(endpoint.getProtocol())) throw new IOException("Last.fm mobile login requires HTTPS");
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("username", usernameOrEmail);
        parameters.put("password", password);
        Response response = request("auth.getMobileSession", parameters, true);
        return new Session(required(response.name), required(response.key));
    }

    public DeliveryQueue.Result scrobble(String sessionKey, Listening.Play play) throws IOException {
        TreeMap<String, String> parameters = listeningParameters(sessionKey, play.track);
        parameters.put("timestamp", Long.toString(play.timestamp));
        try {
            Response response = request("track.scrobble", parameters, true);
            if (response.accepted == 1) return DeliveryQueue.Result.SENT;
            if (response.ignored == 1) return DeliveryQueue.Result.DISCARDED;
            throw new IOException("Incomplete Last.fm scrobble response");
        } catch (ApiError error) {
            if (error.code == 9) return DeliveryQueue.Result.REAUTHENTICATE;
            if (error.code == 11 || error.code == 16 || error.code == 29) return DeliveryQueue.Result.RETRY;
            return DeliveryQueue.Result.DISCARDED;
        }
    }

    public void nowPlaying(String sessionKey, Listening.Track track) throws IOException {
        request("track.updateNowPlaying", listeningParameters(sessionKey, track), true);
    }

    public void favorite(String sessionKey, Listening.Track track, boolean loved) throws IOException {
        TreeMap<String, String> parameters = trackParameters(track);
        parameters.put("sk", sessionKey);
        request(loved ? "track.love" : "track.unlove", parameters, true);
    }

    public Listening.Track fillAlbum(Listening.Track track) throws IOException {
        Response response = request("track.getInfo", trackParameters(track), false);
        if (!Listening.Track.known(response.album)) return track;
        String albumArtist = Listening.Track.known(track.albumArtist) ? track.albumArtist : response.albumArtist;
        return new Listening.Track(track.artist, track.title, response.album, albumArtist, track.duration);
    }

    private static TreeMap<String, String> trackParameters(Listening.Track track) {
        TreeMap<String, String> parameters = new TreeMap<>();
        parameters.put("artist", track.artist);
        parameters.put("track", track.title);
        return parameters;
    }

    private static TreeMap<String, String> listeningParameters(String sessionKey, Listening.Track track) {
        TreeMap<String, String> parameters = trackParameters(track);
        parameters.put("sk", sessionKey);
        parameters.put("duration", Long.toString(track.duration / 1000));
        putOptional(parameters, "album", track.album);
        putOptional(parameters, "albumArtist", track.albumArtist);
        return parameters;
    }

    private static void putOptional(Map<String, String> values, String name, String value) {
        if (value != null && !value.trim().isEmpty() && !value.equalsIgnoreCase("<unknown>")) {
            values.put(name, value);
        }
    }

    private Response request(String method, TreeMap<String, String> parameters, boolean post) throws IOException {
        parameters.put("method", method);
        parameters.put("api_key", key);
        parameters.put("api_sig", signature(parameters, secret));
        StringJoiner form = new StringJoiner("&");
        for (Map.Entry<String, String> field : parameters.entrySet()) {
            form.add(field.getKey() + "=" + URLEncoder.encode(field.getValue(), "UTF-8"));
        }
        URL url = post ? endpoint : new URL(endpoint + "?" + form);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(10_000);
        connection.setInstanceFollowRedirects(false);
        try {
            if (post) {
                byte[] body = form.toString().getBytes(StandardCharsets.UTF_8);
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
                connection.setFixedLengthStreamingMode(body.length);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(body);
                }
            }
            int status = connection.getResponseCode();
            if (status == 429 || status >= 500) throw new IOException("Temporary Last.fm HTTP error");
            try (InputStream input = status >= 400 ? connection.getErrorStream() : connection.getInputStream()) {
                if (input == null || status < 200 || (status >= 300 && status < 400)) {
                    throw new IOException("Missing Last.fm response");
                }
                Response response = parse(input);
                if (response.error >= 0) throw new ApiError(response.error);
                if (!response.ok || status >= 400) throw new IOException("Unsuccessful Last.fm response");
                return response;
            }
        } finally {
            connection.disconnect();
        }
    }

    public static String signature(Map<String, String> parameters, String secret) {
        StringBuilder plain = new StringBuilder();
        new TreeMap<>(parameters).forEach((name, value) -> plain.append(name).append(value));
        return hash("MD5", plain.append(secret).toString());
    }

    static String hash(String algorithm, String value) {
        try {
            byte[] digest = MessageDigest.getInstance(algorithm).digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte item : digest) hex.append(Character.forDigit((item & 255) >>> 4, 16))
                    .append(Character.forDigit(item & 15, 16));
            return hex.toString();
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private static String required(String value) throws IOException {
        if (value == null || value.isEmpty()) throw new IOException("Incomplete Last.fm authentication response");
        return value;
    }

    private static Response parse(InputStream input) throws IOException {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (bytes.size() + count > 131072) throw new IOException("Oversized response");
                bytes.write(buffer, 0, count);
            }
            String xml = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
            if (xml.contains("<!DOCTYPE")) throw new IOException("Unsupported response declaration");
            SAXParserFactory factory = SAXParserFactory.newInstance();
            Response response = new Response();
            factory.newSAXParser().parse(new InputSource(new StringReader(xml)), response);
            return response;
        } catch (Exception error) {
            throw new IOException("Invalid Last.fm response");
        }
    }

    private static final class Response extends DefaultHandler {
        private final StringBuilder text = new StringBuilder();
        boolean ok;
        int error = -1;
        int accepted;
        int ignored;
        String token;
        String name;
        String key;
        String album;
        String albumArtist;
        boolean inAlbum;

        @Override public void startElement(String uri, String local, String tag, Attributes attributes) {
            text.setLength(0);
            if ("lfm".equals(tag)) ok = "ok".equals(attributes.getValue("status"));
            if ("error".equals(tag)) error = Integer.parseInt(attributes.getValue("code"));
            if ("album".equals(tag)) inAlbum = true;
            if ("scrobbles".equals(tag)) {
                accepted = Integer.parseInt(attributes.getValue("accepted"));
                ignored = Integer.parseInt(attributes.getValue("ignored"));
            }
        }

        @Override public void characters(char[] buffer, int start, int count) throws SAXException {
            if (text.length() + count > 32768) throw new SAXException("Response field too long");
            text.append(buffer, start, count);
        }

        @Override public void endElement(String uri, String local, String tag) {
            if ("token".equals(tag)) token = text.toString().trim();
            if ("name".equals(tag)) name = text.toString().trim();
            if ("key".equals(tag)) key = text.toString().trim();
            if (inAlbum && "title".equals(tag)) album = text.toString().trim();
            if (inAlbum && "artist".equals(tag)) albumArtist = text.toString().trim();
            if ("album".equals(tag)) inAlbum = false;
        }
    }
}
