package org.telegram.nothing.settings;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.BuildConfig;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.HashMap;
import java.util.Map;

/**
 * Version-scoped NEW badge tracker for NothingGram.
 * Marks newly introduced features with a crisp Nothing Red "NEW" badge
 * during the release cycle in which they shipped, and clears automatically
 * when upgrading to the next release version.
 */
public final class NothingBadgeHelper {

    public static final String KEY_PURE_AMOLED = "pure_amoled";
    public static final String KEY_LOCAL_MUSIC_TAB = "local_music_tab";
    public static final String KEY_BOTTOM_TABS_EDITOR = "bottom_tabs_editor";
    public static final String KEY_NATIVE_PARTICLES = "native_particles";
    public static final String KEY_SYSTEM_CAMERA = "system_camera";
    public static final String KEY_VIDEO_GESTURES = "video_gestures";
    public static final String KEY_PEEK_POP = "peek_pop";
    public static final String KEY_MD3_PLAYER = "md3_player";
    public static final String KEY_HIDDEN_VAULT = "hidden_vault";
    public static final String KEY_GHOST_HEADER = "ghost_header";
    public static final String KEY_PORTAL_UI = "portal_ui";

    // v0.1.9 (1270) new features — automatically retire on v0.2.0 (1271+)
    public static final String KEY_LIQUID_GLASS_STUDIO = "liquid_glass_studio";
    public static final String KEY_CHOCOLATE_SETTINGS = "chocolate_settings";
    public static final String KEY_UPDATED_FONTS = "updated_fonts";

    // v0.2.0 (1271) new features — stay marked NEW until v0.2.1 (1272+)
    public static final String KEY_FLEX_NET_BOOST = "flex_net_boost";
    public static final String KEY_LIGHT_THEME_UI = "light_theme_ui";
    public static final String KEY_RETRO_GAME = "retro_space_game";

    // v0.2.2 (1273) new features — stay marked NEW until v0.2.3 (1274+)
    public static final String KEY_NOTHING_GIFTS = "nothing_gifts";
    public static final String KEY_EDGE_MOTION = "edge_motion";

    private static final Map<String, Integer> FEATURE_MAX_NEW_CODE = new HashMap<>();

    static {
        // Features active as NEW through v0.1.8 (1269); automatically retire on 1270+
        int v018 = 1269;
        FEATURE_MAX_NEW_CODE.put(KEY_PURE_AMOLED, v018);
        FEATURE_MAX_NEW_CODE.put(KEY_LOCAL_MUSIC_TAB, v018);
        FEATURE_MAX_NEW_CODE.put(KEY_BOTTOM_TABS_EDITOR, v018);
        FEATURE_MAX_NEW_CODE.put(KEY_NATIVE_PARTICLES, v018);
        FEATURE_MAX_NEW_CODE.put(KEY_SYSTEM_CAMERA, v018);
        FEATURE_MAX_NEW_CODE.put(KEY_VIDEO_GESTURES, v018);
        FEATURE_MAX_NEW_CODE.put(KEY_PEEK_POP, v018);
        FEATURE_MAX_NEW_CODE.put(KEY_MD3_PLAYER, v018);
        FEATURE_MAX_NEW_CODE.put(KEY_HIDDEN_VAULT, v018);
        FEATURE_MAX_NEW_CODE.put(KEY_GHOST_HEADER, v018);
        FEATURE_MAX_NEW_CODE.put(KEY_PORTAL_UI, v018);

        int v019 = 1270;
        FEATURE_MAX_NEW_CODE.put("liquid_glass_studio", v019);
        FEATURE_MAX_NEW_CODE.put("chocolate_settings", v019);
        FEATURE_MAX_NEW_CODE.put("updated_fonts", v019);

        int v020 = 1271;
        FEATURE_MAX_NEW_CODE.put(KEY_FLEX_NET_BOOST, v020);
        FEATURE_MAX_NEW_CODE.put(KEY_LIGHT_THEME_UI, v020);
        FEATURE_MAX_NEW_CODE.put(KEY_RETRO_GAME, v020);

        int v022 = 1273;
        FEATURE_MAX_NEW_CODE.put(KEY_NOTHING_GIFTS, v022);
        FEATURE_MAX_NEW_CODE.put(KEY_EDGE_MOTION, v022);
    }

    private NothingBadgeHelper() {
    }

    public static boolean isNew(String featureKey) {
        if (featureKey == null) {
            return false;
        }
        Integer maxCode = FEATURE_MAX_NEW_CODE.get(featureKey);
        return maxCode != null && BuildConfig.VERSION_CODE <= maxCode;
    }

    public static boolean hasAnyNewFeatures() {
        for (Integer maxCode : FEATURE_MAX_NEW_CODE.values()) {
            if (maxCode != null && BuildConfig.VERSION_CODE <= maxCode) {
                return true;
            }
        }
        return false;
    }

    public static TextView createNewPill(Context context) {
        TextView badge = new TextView(context);
        badge.setText("NEW");
        badge.setTypeface(NothingTheme.getNdotFont());
        badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 8.5f);
        badge.setTextColor(0xFFFFFFFF);
        badge.setGravity(Gravity.CENTER);
        badge.setSingleLine(true);
        badge.setPadding(dp(6), dp(1.5f), dp(6), dp(1.5f));

        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(dp(6));
        gd.setColor(NothingTheme.COLOR_NOTHING_RED);
        badge.setBackground(gd);
        return badge;
    }

    public static View makeTitleRow(Context context, TextView titleView, String featureKey) {
        if (!isNew(featureKey)) {
            return titleView;
        }
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(titleView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        TextView pill = createNewPill(context);
        row.addView(pill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 6, 0, 0, 0));
        return row;
    }
}
