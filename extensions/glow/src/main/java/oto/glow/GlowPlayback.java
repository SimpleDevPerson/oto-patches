package oto.glow;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.SeekBar;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

public final class GlowPlayback {
    private static final int PROGRESS = 0x7f0a050b;
    private static final int PLAY_PAUSE = 0x7f0a04d5;
    private static final int PREVIOUS = 0x7f0a04e0;
    private static final int NEXT = 0x7f0a04de;
    private static final int FAVOURITE = 0x7f0a035c;
    private static final int SHUFFLE = 0x7f0a05bb;
    private static final int REPEAT = 0x7f0a0531;
    private static final Set<Drawable> PROGRESS_DRAWABLES = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<Drawable, WeakReference<ClassicTrack>> CLASSIC_TRACKS = new WeakHashMap<>();
    private static final Map<Drawable, WeakReference<ClassicTrack>> CLASSIC_PLAY_ICONS = new WeakHashMap<>();
    private static final Set<Drawable> ROUNDABLE_ICONS = Collections.newSetFromMap(new WeakHashMap<>());
    private static boolean squiggly;
    private static boolean roundedIcons;

    private GlowPlayback() {}

    public static void attach(View root) {
        if (root == null) return;
        GlowSettings.apply(root.getContext());
        SeekBar seek = root.findViewById(PROGRESS);
        if (seek != null && seek.getProgressDrawable() != null) {
            Drawable track = seek.getProgressDrawable();
            PROGRESS_DRAWABLES.add(track);
            track.invalidateSelf();
        }
        attachIcons(root);
    }

    public static void attachClassic(View root, Drawable original) {
        GlowSettings.apply(root.getContext());
        android.util.Log.i("OtoGlow", "attached classic player, rounded=" + roundedIcons);
        SeekBar seek = root.findViewById(PROGRESS);
        ImageView play = root.findViewById(PLAY_PAUSE);
        Drawable wave = seek.getProgressDrawable();
        PROGRESS_DRAWABLES.add(wave);
        ClassicTrack track = new ClassicTrack(seek, original, wave);
        seek.setTag(PROGRESS, track);
        WeakReference<ClassicTrack> reference = new WeakReference<>(track);
        CLASSIC_TRACKS.put(wave, reference);
        CLASSIC_PLAY_ICONS.put(play.getDrawable(), reference);
        track.applyStyle();
        attachIcons(root);
    }

    private static void attachIcons(View root) {
        ImageView play = root.findViewById(PLAY_PAUSE);
        if (play != null && play.getDrawable() != null) {
            play.getDrawable().invalidateSelf();
        }
        wrap(root, PREVIOUS, RoundedIcon.Shape.PREVIOUS);
        wrap(root, NEXT, RoundedIcon.Shape.NEXT);
        wrap(root, FAVOURITE, RoundedIcon.Shape.FAVOURITE);
        wrap(root, SHUFFLE, RoundedIcon.Shape.SHUFFLE);
        wrap(root, REPEAT, RoundedIcon.Shape.REPEAT);
    }

    private static void wrap(View root, int id, RoundedIcon.Shape shape) {
        ImageView view = root.findViewById(id);
        if (view == null) return;
        Drawable original = view.getDrawable();
        if (original == null || original instanceof RoundedIcon) return;
        RoundedIcon icon = new RoundedIcon(original, shape, root.getResources());
        view.setImageDrawable(icon);
        android.util.Log.i("OtoGlow", "wrapped control " + id + ", vector=" + icon.hasFontAwesomeVector());
        // ImageView detaches the old drawable from its callback when installing the wrapper.
        original.setCallback(icon);
        ROUNDABLE_ICONS.add(icon);
    }

    static void configure(boolean wave, boolean icons) {
        if (squiggly != wave) {
            squiggly = wave;
            for (Drawable track : PROGRESS_DRAWABLES) track.invalidateSelf();
            for (WeakReference<ClassicTrack> reference : CLASSIC_TRACKS.values()) {
                ClassicTrack track = reference.get();
                if (track != null) track.applyStyle();
            }
        }
        if (roundedIcons != icons) {
            roundedIcons = icons;
            for (Drawable icon : ROUNDABLE_ICONS) icon.invalidateSelf();
        }
    }

    public static boolean useStraight(Drawable track) {
        return !squiggly && PROGRESS_DRAWABLES.contains(track);
    }

    public static boolean drawStraight(Drawable track, Canvas canvas, Paint elapsed, Paint remaining) {
        if (!PROGRESS_DRAWABLES.contains(track)) return false;
        Rect bounds = track.getBounds();
        float progressX = bounds.left + bounds.width() * (track.getLevel() / 10000f);
        float y = bounds.centerY();
        if (squiggly) {
            float amplitude = Math.max(1f, bounds.height() * 0.42f);
            drawSquigglySegment(canvas, bounds.left, y - amplitude, progressX, y + amplitude, 0f, 0f, elapsed);
            drawSquigglySegment(canvas, progressX, y - amplitude, bounds.right, y + amplitude, 0f, 0f, remaining);
            return true;
        }
        canvas.drawLine(progressX, y, bounds.right, y, remaining);
        if (progressX > bounds.left) canvas.drawLine(bounds.left, y, progressX, y, elapsed);
        return true;
    }

    /** Draw one elapsed or remaining segment of Oto's custom MediaSeekBar as a wave. */
    public static boolean drawSquigglySegment(Canvas canvas, float left, float top, float right,
            float bottom, float leftRadius, float rightRadius, Paint paint) {
        if (!squiggly) return false;
        if (right <= left) return true;
        float height = Math.max(1f, bottom - top);
        float center = (top + bottom) / 2f;
        float amplitude = Math.max(1f, height * 0.42f);
        float stroke = Math.max(1.5f, height * 0.34f);
        float period = Math.max(12f, height * 4.5f);
        float phase = android.os.SystemClock.uptimeMillis() * 0.0025f;
        Paint.Style oldStyle = paint.getStyle();
        Paint.Cap oldCap = paint.getStrokeCap();
        float oldWidth = paint.getStrokeWidth();
        android.graphics.Path path = new android.graphics.Path();
        path.moveTo(left, center + (float) Math.sin(left / period * Math.PI * 2f + phase) * amplitude);
        for (float x = left + period / 10f; x < right; x += period / 10f) {
            float y = center + (float) Math.sin(x / period * Math.PI * 2f + phase) * amplitude;
            path.lineTo(x, y);
        }
        path.lineTo(right, center + (float) Math.sin(right / period * Math.PI * 2f + phase) * amplitude);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(stroke);
        canvas.drawPath(path, paint);
        paint.setStrokeWidth(oldWidth);
        paint.setStrokeCap(oldCap);
        paint.setStyle(oldStyle);
        return true;
    }

    public static void updatePlayIcon(Drawable icon, Paint paint) {
        // Oto animates this drawable between its own play and pause paths.
    }

    static boolean useRoundedIcons() {
        return roundedIcons;
    }

    public static void playState(Drawable playIcon, boolean playing) {
        WeakReference<ClassicTrack> reference = CLASSIC_PLAY_ICONS.get(playIcon);
        ClassicTrack track = reference == null ? null : reference.get();
        if (track != null) track.setPlaying(playing);
    }

    public static float classicAmplitude(Drawable wave) {
        ClassicTrack track = classicTrack(wave);
        return track == null ? -1f : track.amplitude;
    }

    public static boolean classicPlaying(Drawable wave) {
        ClassicTrack track = classicTrack(wave);
        return track != null && track.playing;
    }

    private static ClassicTrack classicTrack(Drawable wave) {
        WeakReference<ClassicTrack> reference = CLASSIC_TRACKS.get(wave);
        return reference == null ? null : reference.get();
    }

    private static final class ClassicTrack {
        private final SeekBar seek;
        private final Drawable original;
        private final Drawable wave;
        private boolean playing;
        private float amplitude;
        private ValueAnimator animation;

        ClassicTrack(SeekBar seek, Drawable original, Drawable wave) {
            this.seek = seek;
            this.original = original;
            this.wave = wave;
        }

        void applyStyle() {
            Drawable target = squiggly ? wave : original;
            if (seek.getProgressDrawable() != target) seek.setProgressDrawable(target);
            if (squiggly) {
                wave.setLevel(Math.round(10000f * seek.getProgress() / Math.max(1, seek.getMax())));
                wave.invalidateSelf();
            }
        }

        void setPlaying(boolean active) {
            if (playing == active) return;
            playing = active;
            if (animation != null) animation.cancel();
            animation = ValueAnimator.ofFloat(amplitude, active ? 1f : 0f);
            animation.setDuration(active ? 800L : 550L);
            if (active) animation.setStartDelay(60L);
            animation.addUpdateListener(value -> {
                amplitude = (float) value.getAnimatedValue();
                if (squiggly) wave.invalidateSelf();
            });
            animation.start();
        }
    }
}
