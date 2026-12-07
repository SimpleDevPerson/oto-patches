package oto.navigation;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class LayoutChoice {
    private static final String TITLE = "Barra di navigazione e player";
    private static final String PREFS = "oto_navigation";
    private static final String KEY = "layout";
    private static final String COVER_GLOW = "cover_glow";
    private static final String FROSTED_NAVIGATION = "frosted_navigation";
    private static final int FLOATING_NAVIGATION = 0;
    private static final int MATERIAL = 1;
    private static final int FLOATING_PLAYER = 2;
    private static final String[] OPTIONS = {"Barra fluttuante", "Material 3 Expressive", "Barra e player fluttuanti"};
    private static final int SETTINGS_HEADING = 0x7f0d00ab;
    private static final int SETTINGS_ACTION = 0x7f0d00b3;
    private static final int SETTINGS_TOGGLE = 0x7f0d00b2;
    private static final int SETTINGS_MARGIN = 0x7f070047;
    private static final int CARD_SURFACE = 0x7f04017a;
    private static final int ROW_TITLE = 0x7f0a03c5;
    private static final int ROW_SUMMARY = 0x7f0a03c2;
    private static final int ROW_VALUE = 0x7f0a03c7;
    private static final int ROW_TOGGLE = 0x7f0a03c3;
    private static final String THEME_FRAGMENT = "com.piyush.music.fragments.theme.ThemeFragment";
    private static volatile int cachedLayout = -1;
    private static volatile Boolean cachedGlow;
    private static volatile Boolean cachedFrosted;

    private LayoutChoice() {}

    public static boolean useFloatingNavigation(View bar) {
        return layout(bar.getContext()) != MATERIAL;
    }

    static boolean useFloatingPlayer(View view) {
        return layout(view.getContext()) == FLOATING_PLAYER;
    }

    static boolean extendGlowUnderNavigation(Context context) {
        return layout(context) == FLOATING_NAVIGATION;
    }

    static boolean useCoverGlow(Context context) {
        Boolean enabled = cachedGlow;
        if (enabled == null) {
            enabled = preferences(context).getBoolean(COVER_GLOW, false);
            cachedGlow = enabled;
        }
        return enabled;
    }

    static boolean useFrostedNavigation(Context context) {
        Boolean enabled = cachedFrosted;
        if (enabled == null) {
            enabled = preferences(context).getBoolean(FROSTED_NAVIGATION, false);
            cachedFrosted = enabled;
        }
        return enabled;
    }

    public static void addThemeSection(LinearLayout page, Object fragment) {
        if (!THEME_FRAGMENT.equals(fragment.getClass().getName())) return;
        Context context = page.getContext();
        LayoutInflater inflater = LayoutInflater.from(context);
        TextView heading = (TextView) inflater.inflate(SETTINGS_HEADING, page, false);
        heading.setText(TITLE);
        heading.setAccessibilityHeading(true);
        page.addView(heading);

        LinearLayout group = new LinearLayout(context);
        group.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable surface = new GradientDrawable();
        surface.setCornerRadius(24 * context.getResources().getDisplayMetrics().density);
        TypedArray attributes = context.obtainStyledAttributes(new int[]{CARD_SURFACE});
        try {
            surface.setColor(attributes.getColor(0, Color.TRANSPARENT));
        } finally {
            attributes.recycle();
        }
        group.setBackground(surface);
        group.setClipToOutline(true);
        int margin = context.getResources().getDimensionPixelSize(SETTINGS_MARGIN);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMarginStart(margin);
        params.setMarginEnd(margin);
        page.addView(group, params);

        View row = inflater.inflate(SETTINGS_ACTION, group, false);
        ((TextView) row.findViewById(ROW_TITLE)).setText("Layout");
        row.findViewById(ROW_SUMMARY).setVisibility(View.GONE);
        TextView value = row.findViewById(ROW_VALUE);
        value.setText(OPTIONS[layout(context)]);
        row.setOnClickListener(view -> new AlertDialog.Builder(context)
                .setTitle(TITLE)
                .setSingleChoiceItems(OPTIONS, layout(context), (dialog, choice) -> {
                    dialog.dismiss();
                    if (choice == layout(context)) return;
                    preferences(context).edit().putInt(KEY, choice).apply();
                    cachedLayout = choice;
                    value.setText(OPTIONS[choice]);
                    Activity activity = activity(context);
                    if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) activity.recreate();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
        group.addView(row);

        addToggle(inflater, group, "Glow del mini player", "Usa i colori della copertina del brano",
                useCoverGlow(context), (button, checked) -> {
            preferences(context).edit().putBoolean(COVER_GLOW, checked).apply();
            cachedGlow = checked;
            MiniPlayerGlow.preferenceChanged();
        });
        addToggle(inflater, group, "Vetro satinato della barra", "Applica il vetro satinato ai layout con barra fluttuante",
                useFrostedNavigation(context), (button, checked) -> {
            preferences(context).edit().putBoolean(FROSTED_NAVIGATION, checked).apply();
            cachedFrosted = checked;
            Activity activity = activity(context);
            if (activity != null) FloatingNavigation.frostedChanged(activity);
        });
    }

    private static void addToggle(LayoutInflater inflater, LinearLayout group, String title, String summary,
                                  boolean enabled, CompoundButton.OnCheckedChangeListener listener) {
        View row = inflater.inflate(SETTINGS_TOGGLE, group, false);
        ((TextView) row.findViewById(ROW_TITLE)).setText(title);
        ((TextView) row.findViewById(ROW_SUMMARY)).setText(summary);
        CompoundButton toggle = row.findViewById(ROW_TOGGLE);
        toggle.setContentDescription(title);
        toggle.setChecked(enabled);
        toggle.setOnCheckedChangeListener(listener);
        row.setOnClickListener(view -> toggle.toggle());
        group.addView(row);
    }

    private static int layout(Context context) {
        if (cachedLayout >= 0) return cachedLayout;
        int selected = preferences(context).getInt(KEY, FLOATING_NAVIGATION);
        cachedLayout = selected >= 0 && selected < OPTIONS.length ? selected : FLOATING_NAVIGATION;
        return cachedLayout;
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static Activity activity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }
}
