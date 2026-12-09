package oto.sources;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.Surface;
import android.view.TextureView;
import java.io.IOException;
import java.util.Collections;

final class CanvasVideo extends TextureView implements TextureView.SurfaceTextureListener {
    private String source = "";
    private MediaPlayer player;
    private Surface surface;
    private boolean ready;
    private boolean playing;

    CanvasVideo(Context context) {
        super(context);
        setOpaque(false);
        setAlpha(0f);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setSurfaceTextureListener(this);
    }

    void update(String next, boolean playing) {
        this.playing = playing;
        if (!source.equals(next)) {
            release();
            source = next;
            prepare();
        }
        syncPlaying();
    }

    private void prepare() {
        if (source.isEmpty() || !isAvailable() || player != null) return;
        MediaPlayer video = new MediaPlayer();
        player = video;
        try {
            surface = new Surface(getSurfaceTexture());
            video.setSurface(surface);
            if (source.startsWith("https://")) {
                video.setDataSource(getContext(), Uri.parse(source),
                        Collections.singletonMap("android-allow-cross-domain-redirect", "0"));
            } else if (source.startsWith("content://")) {
                video.setDataSource(getContext(), Uri.parse(source));
            } else {
                video.setDataSource(source);
            }
            video.setVolume(0f, 0f);
            video.setLooping(true);
            video.setOnVideoSizeChangedListener((current, width, height) -> {
                if (current == player) fit(width, height);
            });
            video.setOnPreparedListener(current -> {
                if (current != player) return;
                ready = true;
                fit(current.getVideoWidth(), current.getVideoHeight());
                syncPlaying();
            });
            video.setOnInfoListener((current, what, extra) -> {
                if (current == player && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) setAlpha(1f);
                return false;
            });
            video.setOnErrorListener((current, what, extra) -> {
                if (current == player) release();
                return true;
            });
            video.prepareAsync();
        } catch (IOException | RuntimeException error) {
            release();
        }
    }

    private void syncPlaying() {
        if (!ready || player == null) return;
        try {
            if (playing && !player.isPlaying()) player.start();
            if (!playing && player.isPlaying()) player.pause();
        } catch (IllegalStateException error) {
            release();
        }
    }

    private void fit(int width, int height) {
        if (getWidth() <= 0 || getHeight() <= 0 || width <= 0 || height <= 0) return;
        float scale = Math.min((float) getWidth() / width, (float) getHeight() / height);
        Matrix transform = new Matrix();
        transform.setScale(width * scale / getWidth(), height * scale / getHeight(),
                getWidth() / 2f, getHeight() / 2f);
        setTransform(transform);
    }

    private void release() {
        ready = false;
        setAlpha(0f);
        if (player != null) {
            player.release();
            player = null;
        }
        if (surface != null) {
            surface.release();
            surface = null;
        }
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) { prepare(); }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
        if (ready && player != null) fit(player.getVideoWidth(), player.getVideoHeight());
    }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        release();
        return true;
    }

    @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) {}
}
