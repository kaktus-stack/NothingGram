package org.telegram.nothing.gifts;

import android.graphics.Color;

import org.json.JSONObject;
import org.telegram.nothing.NothingLocale;

import java.util.Locale;

/**
 * Collectible NothingGram Gift model with full visual rarity criteria:
 * - 4 glow smoke colors: nothing_red, black, silver, gold
 * - Base background palette + rare "transparent" (no background)
 * - Moving background patterns: lightning, stars, dots, diamonds, hearts, snow,
 *   rare "none" (no pattern), mega-rare "echo" (mini gift duplicates orbiting)
 * - 6-digit issue number starting from #000000
 */
public class NothingGift {

    // Known gift types
    public static final String TYPE_DEATH_GIRL = "death_girl";
    public static final String TYPE_YES_MEME = "yes_meme";
    public static final String TYPE_LARP_AWARD = "larp_award";
    public static final String TYPE_SANTA_DEATH_GIRL = "santa_death_girl";
    public static final String TYPE_SANTA_KAKTUS = "santa_kaktus";

    // 4 glow smoke colors
    public static final String GLOW_NOTHING_RED = "nothing_red";
    public static final String GLOW_BLACK = "black";
    public static final String GLOW_SILVER = "silver";
    public static final String GLOW_GOLD = "gold";
    public static final String[] ALL_GLOWS = {GLOW_NOTHING_RED, GLOW_BLACK, GLOW_SILVER, GLOW_GOLD};

    // Background palette + rare transparent
    public static final String BG_OBSIDIAN = "obsidian";
    public static final String BG_CRIMSON = "crimson";
    public static final String BG_MIDNIGHT = "midnight";
    public static final String BG_SLATE = "slate";
    public static final String BG_EMERALD = "emerald";
    public static final String BG_AMBER = "amber";
    public static final String BG_PLUM = "plum";
    public static final String BG_SNOW = "snow";
    public static final String BG_TRANSPARENT = "transparent"; // rare
    public static final String[] ALL_BGS = {
            BG_OBSIDIAN, BG_CRIMSON, BG_MIDNIGHT, BG_SLATE,
            BG_EMERALD, BG_AMBER, BG_PLUM, BG_SNOW, BG_TRANSPARENT
    };

    // Moving background patterns + rare none + mega-rare echo
    public static final String PATTERN_LIGHTNING = "lightning";
    public static final String PATTERN_STARS = "stars";
    public static final String PATTERN_DOTS = "dots";
    public static final String PATTERN_DIAMONDS = "diamonds";
    public static final String PATTERN_HEARTS = "hearts";
    public static final String PATTERN_SNOW = "snow";
    public static final String PATTERN_NONE = "none"; // rare
    public static final String PATTERN_ECHO = "echo"; // mega-rare: mini duplicates orbiting
    public static final String[] ALL_PATTERNS = {
            PATTERN_LIGHTNING, PATTERN_STARS, PATTERN_DOTS, PATTERN_DIAMONDS,
            PATTERN_HEARTS, PATTERN_SNOW, PATTERN_NONE, PATTERN_ECHO
    };

    public final long id;
    public final String giftType;
    public final String title;
    public final String description;
    public final int issueNumber;
    public final String glow;
    public final String bg;
    public final String pattern;
    public final String fromName;
    public final long dateSec;
    public boolean equipped;

    public NothingGift(
            long id,
            String giftType,
            String title,
            String description,
            int issueNumber,
            String glow,
            String bg,
            String pattern,
            String fromName,
            long dateSec,
            boolean equipped
    ) {
        this.id = id;
        this.giftType = giftType != null ? giftType : TYPE_DEATH_GIRL;
        this.title = title != null && !title.isEmpty() ? title : defaultTitle(this.giftType);
        this.description = description != null ? description : "";
        this.issueNumber = Math.max(0, issueNumber);
        this.glow = normalizeGlow(glow);
        this.bg = normalizeBg(bg);
        this.pattern = normalizePattern(pattern);
        this.fromName = fromName != null ? fromName : "";
        this.dateSec = dateSec;
        this.equipped = equipped;
    }

    public static String normalizeGlow(String g) {
        if (g == null) return GLOW_NOTHING_RED;
        switch (g.toLowerCase(Locale.US)) {
            case "red":
            case GLOW_NOTHING_RED:
                return GLOW_NOTHING_RED;
            case GLOW_BLACK:
                return GLOW_BLACK;
            case GLOW_SILVER:
                return GLOW_SILVER;
            case GLOW_GOLD:
                return GLOW_GOLD;
            default:
                return GLOW_NOTHING_RED;
        }
    }

    public static String normalizeBg(String b) {
        if (b == null) return BG_OBSIDIAN;
        for (String opt : ALL_BGS) {
            if (opt.equalsIgnoreCase(b)) return opt;
        }
        return BG_OBSIDIAN;
    }

    public static String normalizePattern(String p) {
        if (p == null) return PATTERN_STARS;
        for (String opt : ALL_PATTERNS) {
            if (opt.equalsIgnoreCase(p)) return opt;
        }
        return PATTERN_STARS;
    }

    public static String defaultTitle(String type) {
        if (TYPE_YES_MEME.equals(type)) {
            return "YES!";
        }
        if (TYPE_LARP_AWARD.equals(type)) {
            return NothingLocale.tr("Larp Award", "Ларп Авард");
        }
        if (TYPE_SANTA_DEATH_GIRL.equals(type)) {
            return NothingLocale.tr("Death Girl (NY 2027)", "Девочка смерть (Новый год)");
        }
        if (TYPE_SANTA_KAKTUS.equals(type)) {
            return NothingLocale.tr("Kaktus (NY 2027)", "Кактус (Новый год)");
        }
        return NothingLocale.tr("Death Girl", "Девочка смерть");
    }

    public String formattedIssue() {
        return String.format(Locale.US, "#%06d", Math.max(0, issueNumber));
    }

    public boolean isTransparentBg() {
        return BG_TRANSPARENT.equals(bg);
    }

    public boolean isEchoPattern() {
        return PATTERN_ECHO.equals(pattern);
    }

    public boolean isNoPattern() {
        return PATTERN_NONE.equals(pattern);
    }

    /** Primary smoke glow color (ARGB opaque base). */
    public int getGlowColor() {
        return glowColorOf(glow);
    }

    public static int glowColorOf(String glow) {
        switch (normalizeGlow(glow)) {
            case GLOW_GOLD:
                return 0xFFFFC947;
            case GLOW_SILVER:
                return 0xFFD4DBE4;
            case GLOW_BLACK:
                return 0xFF0A0A0E;
            case GLOW_NOTHING_RED:
            default:
                return 0xFFD71921;
        }
    }

    /** Secondary rim color so black smoke stays visible on dark AMOLED screens. */
    public int getGlowRimColor() {
        switch (glow) {
            case GLOW_GOLD:
                return 0xFFFFE59A;
            case GLOW_SILVER:
                return 0xFFFFFFFF;
            case GLOW_BLACK:
                return 0xFF5A5D68;
            case GLOW_NOTHING_RED:
            default:
                return 0xFFFF4B55;
        }
    }

    public int[] getBgGradientColors() {
        return bgGradientOf(bg);
    }

    public static int[] bgGradientOf(String bg) {
        switch (normalizeBg(bg)) {
            case BG_CRIMSON:
                return new int[]{0xFF2B0A0D, 0xFF140507};
            case BG_MIDNIGHT:
                return new int[]{0xFF101933, 0xFF070B18};
            case BG_SLATE:
                return new int[]{0xFF252830, 0xFF111318};
            case BG_EMERALD:
                return new int[]{0xFF0C2A22, 0xFF061511};
            case BG_AMBER:
                return new int[]{0xFF33220B, 0xFF160E04};
            case BG_PLUM:
                return new int[]{0xFF261233, 0xFF110718};
            case BG_SNOW:
                return new int[]{0xFFE8ECF2, 0xFFCFD6E0};
            case BG_TRANSPARENT:
                return new int[]{Color.TRANSPARENT, Color.TRANSPARENT};
            case BG_OBSIDIAN:
            default:
                return new int[]{0xFF17171C, 0xFF09090C};
        }
    }

    public boolean isLightBg() {
        return BG_SNOW.equals(bg);
    }

    public String getGlowLabel() {
        return glowLabelOf(glow);
    }

    public static String glowLabelOf(String glow) {
        switch (normalizeGlow(glow)) {
            case GLOW_GOLD:
                return NothingLocale.tr("Gold", "Золотой");
            case GLOW_SILVER:
                return NothingLocale.tr("Silver", "Серебряный");
            case GLOW_BLACK:
                return NothingLocale.tr("Black", "Чёрный");
            case GLOW_NOTHING_RED:
            default:
                return "Nothing Red";
        }
    }

    public String getBgLabel() {
        return bgLabelOf(bg);
    }

    public static String bgLabelOf(String bg) {
        switch (normalizeBg(bg)) {
            case BG_CRIMSON:
                return NothingLocale.tr("Crimson", "Бордовый");
            case BG_MIDNIGHT:
                return NothingLocale.tr("Midnight", "Полночь");
            case BG_SLATE:
                return NothingLocale.tr("Slate", "Графит");
            case BG_EMERALD:
                return NothingLocale.tr("Emerald", "Изумруд");
            case BG_AMBER:
                return NothingLocale.tr("Amber", "Янтарь");
            case BG_PLUM:
                return NothingLocale.tr("Plum", "Слива");
            case BG_SNOW:
                return NothingLocale.tr("Snow", "Снег");
            case BG_TRANSPARENT:
                return NothingLocale.tr("Transparent (Rare)", "Прозрачный (редкий)");
            case BG_OBSIDIAN:
            default:
                return NothingLocale.tr("Obsidian", "Обсидиан");
        }
    }

    public String getPatternLabel() {
        return patternLabelOf(pattern);
    }

    public static String patternLabelOf(String pattern) {
        switch (normalizePattern(pattern)) {
            case PATTERN_LIGHTNING:
                return NothingLocale.tr("Lightning", "Молнии");
            case PATTERN_STARS:
                return NothingLocale.tr("Stars", "Звёздочки");
            case PATTERN_DOTS:
                return NothingLocale.tr("Dot Matrix", "Точки");
            case PATTERN_DIAMONDS:
                return NothingLocale.tr("Diamonds", "Ромбы");
            case PATTERN_HEARTS:
                return NothingLocale.tr("Hearts", "Сердца");
            case PATTERN_SNOW:
                return NothingLocale.tr("Snowflakes", "Снежинки");
            case PATTERN_NONE:
                return NothingLocale.tr("None (Rare)", "Без узора (редкий)");
            case PATTERN_ECHO:
                return NothingLocale.tr("Orbit Echoes (Mega Rare)", "Дубликаты по орбите (мега-раритет)");
            default:
                return pattern;
        }
    }

    public int getRarityScore() {
        int score = 0;
        if (PATTERN_ECHO.equals(pattern)) score += 4;
        else if (PATTERN_NONE.equals(pattern)) score += 2;
        if (BG_TRANSPARENT.equals(bg)) score += 2;
        if (GLOW_GOLD.equals(glow)) score += 2;
        else if (GLOW_SILVER.equals(glow) || GLOW_BLACK.equals(glow)) score += 1;
        if (issueNumber == 0) score += 3;
        else if (issueNumber < 10) score += 1;
        return score;
    }

    public String getRarityLabel() {
        int s = getRarityScore();
        if (s >= 6 || PATTERN_ECHO.equals(pattern)) {
            return NothingLocale.tr("MEGA RARE", "МЕГА-РАРИТЕТ");
        }
        if (s >= 4) {
            return NothingLocale.tr("EPIC", "ЭПИЧЕСКИЙ");
        }
        if (s >= 2) {
            return NothingLocale.tr("RARE", "РЕДКИЙ");
        }
        return NothingLocale.tr("COMMON", "БАЗОВЫЙ");
    }

    public int getRarityColor() {
        int s = getRarityScore();
        if (s >= 6 || PATTERN_ECHO.equals(pattern)) return 0xFFFFC947;
        if (s >= 4) return 0xFFD71921;
        if (s >= 2) return 0xFF9EC5FE;
        return 0xFF9CA3AF;
    }

    public NothingGift copyWithEquipped(boolean eq) {
        return new NothingGift(id, giftType, title, description, issueNumber, glow, bg, pattern, fromName, dateSec, eq);
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("gift_type", giftType);
            o.put("title", title);
            o.put("description", description);
            o.put("issue_number", issueNumber);
            o.put("glow", glow);
            o.put("bg", bg);
            o.put("pattern", pattern);
            o.put("from_name", fromName);
            o.put("date_sec", dateSec);
            o.put("equipped", equipped);
        } catch (Throwable ignored) {}
        return o;
    }

    public static NothingGift fromJson(JSONObject o) {
        if (o == null) return null;
        return new NothingGift(
                o.optLong("id", 0L),
                o.optString("gift_type", TYPE_DEATH_GIRL),
                o.optString("title", ""),
                o.optString("description", ""),
                o.optInt("issue_number", 0),
                o.optString("glow", GLOW_NOTHING_RED),
                o.optString("bg", BG_OBSIDIAN),
                o.optString("pattern", PATTERN_STARS),
                o.optString("from_name", ""),
                o.optLong("date_sec", 0L),
                o.optBoolean("equipped", false)
        );
    }
}
