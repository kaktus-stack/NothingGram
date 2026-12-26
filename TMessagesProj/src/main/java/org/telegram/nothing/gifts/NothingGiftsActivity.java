package org.telegram.nothing.gifts;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ui.NothingSwitch;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;

/**
 * Interactive NothingGram Gifts settings & read-only live collectible preview studio.
 * Lets users control avatar orbit mode, toggle own avatar in chats,
 * and preview every glow / background / pattern / mega-rare echo combination live.
 */
public class NothingGiftsActivity extends BaseFragment {

    private String previewType = NothingGift.TYPE_DEATH_GIRL;
    private String previewGlow = NothingGift.GLOW_NOTHING_RED;
    private String previewBg = NothingGift.BG_TRANSPARENT;
    private String previewPattern = NothingGift.PATTERN_ECHO;

    private NothingGiftTileView previewTile;
    private View orbitPreviewView;
    private TextView previewMetaTv;
    private TextView[] orbitChips;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(org.telegram.messenger.R.drawable.ic_ab_back);
        actionBar.setTitle(NothingLocale.tr("NothingGram Gifts", "Подарки NothingGram"));
        actionBar.setBackgroundColor(NothingTheme.bg());
        actionBar.setTitleColor(NothingTheme.textPrimary());
        actionBar.setItemsColor(NothingTheme.textPrimary(), false);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(NothingTheme.bg());
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(28));

        // 1. Live Preview Card
        LinearLayout previewCard = makeCard(context);
        previewCard.setGravity(Gravity.CENTER_HORIZONTAL);
        previewCard.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(18), AndroidUtilities.dp(16), AndroidUtilities.dp(16));

        LinearLayout previewRow = new LinearLayout(context);
        previewRow.setOrientation(LinearLayout.HORIZONTAL);
        previewRow.setGravity(Gravity.CENTER);
        previewCard.addView(previewRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        previewTile = new NothingGiftTileView(context);
        previewTile.setCornerRadiusDp(22f);
        previewRow.addView(previewTile, LayoutHelper.createLinear(154, 154, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        // Live 3D comet-tail orbit preview around a sample avatar circle
        orbitPreviewView = new View(context) {
            private final android.graphics.Paint circlePaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Paint ringPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Paint initPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

            {
                circlePaint.setColor(0xFF1F2026);
                ringPaint.setStyle(android.graphics.Paint.Style.STROKE);
                ringPaint.setStrokeWidth(AndroidUtilities.dpf2(1.5f));
                ringPaint.setColor(0x44FFFFFF);
                initPaint.setColor(0xFFE5E7EB);
                initPaint.setTextAlign(android.graphics.Paint.Align.CENTER);
                initPaint.setTypeface(NothingTheme.getNdotFont());
                initPaint.setTextSize(AndroidUtilities.dp(20));
            }

            @Override
            protected void onDraw(android.graphics.Canvas canvas) {
                float cx = getWidth() * 0.5f;
                float cy = getHeight() * 0.5f;
                float avR = Math.min(getWidth(), getHeight()) * 0.28f;
                NothingGift g = buildPreviewGift();
                long uid = UserConfig.getInstance(currentAccount).getClientUserId();
                java.util.List<NothingGift> previewList = java.util.Collections.singletonList(g);
                NothingGiftOrbitRenderer.drawOrbits(canvas, previewList, cx, cy, avR, uid, false);
                canvas.drawCircle(cx, cy, avR, circlePaint);
                canvas.drawCircle(cx, cy, avR, ringPaint);
                float base = cy - (initPaint.descent() + initPaint.ascent()) * 0.5f;
                canvas.drawText("NG", cx, base, initPaint);
                NothingGiftOrbitRenderer.drawOrbits(canvas, previewList, cx, cy, avR, uid, true);
                if (isAttachedToWindow() && getVisibility() == VISIBLE) {
                    postInvalidateOnAnimation();
                }
            }
        };
        previewRow.addView(orbitPreviewView, LayoutHelper.createLinear(154, 154, Gravity.CENTER_VERTICAL));

        previewMetaTv = new TextView(context);
        previewMetaTv.setTextColor(NothingTheme.textPrimary());
        previewMetaTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        previewMetaTv.setGravity(Gravity.CENTER);
        previewCard.addView(previewMetaTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        previewTile.setOnClickListener(v -> NothingGiftSheet.show(
                context,
                UserConfig.getInstance(currentAccount).getClientUserId(),
                buildPreviewGift(),
                false,
                null
        ));

        root.addView(previewCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 2. Orbit settings card
        addSectionTitle(root, context, NothingLocale.tr("Avatar orbit", "Орбита вокруг аватарки"));
        LinearLayout orbitCard = makeCard(context);

        LinearLayout modeRow = new LinearLayout(context);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] modeLabels = {
                NothingLocale.tr("Everywhere", "Везде"),
                NothingLocale.tr("Profile", "Профиль"),
                NothingLocale.tr("Off", "Выкл")
        };
        orbitChips = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int mode = i;
            TextView chip = makeChip(context, modeLabels[i], NothingGiftManager.getOrbitMode() == i, 0);
            chip.setOnClickListener(v -> {
                NothingGiftManager.setOrbitMode(mode);
                updateOrbitChips();
            });
            orbitChips[i] = chip;
            modeRow.addView(chip, LayoutHelper.createLinear(0, 38, 1f, i == 0 ? 0 : 4, 0, i == 2 ? 0 : 4, 0));
        }
        orbitCard.addView(modeRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        // Toggle own avatar beside outgoing messages in chats
        LinearLayout ownAvRow = new LinearLayout(context);
        ownAvRow.setOrientation(LinearLayout.HORIZONTAL);
        ownAvRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout ownAvCol = new LinearLayout(context);
        ownAvCol.setOrientation(LinearLayout.VERTICAL);
        TextView ownAvTitle = new TextView(context);
        ownAvTitle.setText(NothingLocale.tr("Show my avatar in chats", "Показывать мою аватарку в чатах"));
        ownAvTitle.setTextColor(NothingTheme.textPrimary());
        ownAvTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        ownAvCol.addView(ownAvTitle);
        TextView ownAvSub = new TextView(context);
        ownAvSub.setText(NothingLocale.tr("Displays your avatar & orbiting gifts next to your messages", "Аватарка и подарки на орбите рядом с твоими сообщениями"));
        ownAvSub.setTextColor(NothingTheme.textMuted());
        ownAvSub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        ownAvCol.addView(ownAvSub);
        ownAvRow.addView(ownAvCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 12, 0));

        NothingSwitch ownAvSwitch = new NothingSwitch(context);
        ownAvSwitch.setChecked(NothingGiftManager.isShowOwnAvatarInChats(), false);
        ownAvSwitch.setOnCheckedChangeListener((sw, checked) -> NothingGiftManager.setShowOwnAvatarInChats(checked));
        ownAvRow.setOnClickListener(v -> ownAvSwitch.setChecked(!ownAvSwitch.isChecked(), true));
        ownAvRow.addView(ownAvSwitch, LayoutHelper.createLinear(48, 28));
        orbitCard.addView(ownAvRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        root.addView(orbitCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 3. Interactive Gift Studio selectors
        addSectionTitle(root, context, NothingLocale.tr("Collectible preview studio", "Конструктор превью"));
        LinearLayout studioCard = makeCard(context);

        addRowSelector(studioCard, context, NothingLocale.tr("Gift", "Подарок"),
                new String[]{NothingGift.TYPE_DEATH_GIRL, NothingGift.TYPE_YES_MEME, NothingGift.TYPE_LARP_AWARD, NothingGift.TYPE_SANTA_DEATH_GIRL, NothingGift.TYPE_SANTA_KAKTUS},
                new String[]{
                        NothingLocale.tr("Death Girl", "Девочка смерть"),
                        "YES!",
                        NothingLocale.tr("Larp Award (OG)", "Ларп Авард (Олдам)"),
                        NothingLocale.tr("Death Girl (NY)", "Девочка смерть (НГ)"),
                        NothingLocale.tr("Kaktus (NY)", "Кактус (НГ)")
                },
                () -> previewType,
                val -> { previewType = val; updatePreview(); });

        addRowSelector(studioCard, context, NothingLocale.tr("Glow smoke (4)", "Свечение (4 цвета)"),
                NothingGift.ALL_GLOWS,
                new String[]{"Nothing Red", NothingLocale.tr("Black", "Чёрный"), NothingLocale.tr("Silver", "Серебро"), NothingLocale.tr("Gold", "Золото")},
                () -> previewGlow,
                val -> { previewGlow = val; updatePreview(); });

        addRowSelector(studioCard, context, NothingLocale.tr("Background", "Фон плитки"),
                NothingGift.ALL_BGS,
                new String[]{
                        NothingLocale.tr("Obsidian", "Обсидиан"),
                        NothingLocale.tr("Crimson", "Бордо"),
                        NothingLocale.tr("Midnight", "Полночь"),
                        NothingLocale.tr("Slate", "Графит"),
                        NothingLocale.tr("Emerald", "Изумруд"),
                        NothingLocale.tr("Amber", "Янтарь"),
                        NothingLocale.tr("Plum", "Слива"),
                        NothingLocale.tr("Snow", "Снег"),
                        NothingLocale.tr("None (Rare)", "Прозрачный ★"),
                },
                () -> previewBg,
                val -> { previewBg = val; updatePreview(); });

        addRowSelector(studioCard, context, NothingLocale.tr("Pattern", "Узор на фоне"),
                NothingGift.ALL_PATTERNS,
                new String[]{
                        NothingLocale.tr("Lightning", "Молнии"),
                        NothingLocale.tr("Stars", "Звёздочки"),
                        NothingLocale.tr("Dots", "Точки"),
                        NothingLocale.tr("Diamonds", "Ромбы"),
                        NothingLocale.tr("Hearts", "Сердца"),
                        NothingLocale.tr("Snow", "Снежинки"),
                        NothingLocale.tr("None ★", "Без узора ★"),
                        NothingLocale.tr("Echoes ★★", "Дубликаты ★★"),
                },
                () -> previewPattern,
                val -> { previewPattern = val; updatePreview(); });

        TextView previewHintTv = new TextView(context);
        previewHintTv.setText(NothingLocale.tr(
                "Preview only — real collectibles are issued via NothingGram giveaways and synced from server.",
                "Только просмотр комбинаций — настоящие подарки выдаются через сервер и розыгрыши NothingGram."
        ));
        previewHintTv.setTextColor(NothingTheme.textMuted());
        previewHintTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.8f);
        previewHintTv.setGravity(Gravity.CENTER);
        previewHintTv.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(2));
        studioCard.addView(previewHintTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        root.addView(studioCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 4. Sync button
        TextView syncBtn = new TextView(context);
        syncBtn.setText(NothingLocale.tr("Sync gifts from server", "Обновить подарки с сервера"));
        syncBtn.setTextColor(NothingTheme.textPrimary());
        syncBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        syncBtn.setTypeface(Typeface.DEFAULT_BOLD);
        syncBtn.setGravity(Gravity.CENTER);
        syncBtn.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));
        GradientDrawable sBg = new GradientDrawable();
        sBg.setColor(NothingTheme.card());
        sBg.setStroke(AndroidUtilities.dp(1), NothingTheme.borderSubtle());
        sBg.setCornerRadius(AndroidUtilities.dp(14));
        syncBtn.setBackground(sBg);
        syncBtn.setOnClickListener(v -> {
            NothingGiftManager.syncAllEquippedIfNeeded(true);
            NothingGiftManager.fetchUserGifts(UserConfig.getInstance(currentAccount).getClientUserId(), true);
            Toast.makeText(context, NothingLocale.tr("Syncing...", "Синхронизация..."), Toast.LENGTH_SHORT).show();
        });
        root.addView(syncBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        scroll.addView(root);
        fragmentView = scroll;
        updatePreview();
        return fragmentView;
    }

    private NothingGift buildPreviewGift() {
        String desc = NothingGift.TYPE_LARP_AWARD.equals(previewType)
                ? NothingLocale.tr("Exclusive collectible gift for NothingGram OGs.", "Эксклюзивный подарок для олдов NothingGram.")
                : (NothingGift.TYPE_SANTA_DEATH_GIRL.equals(previewType) || NothingGift.TYPE_SANTA_KAKTUS.equals(previewType))
                ? NothingLocale.tr("Limited pixel-art New Year 2026->2027 quest gift.", "Лимитированный пиксель-арт подарок из новогоднего квеста 2026.")
                : NothingLocale.tr("Live preview of collectible attributes.", "Живое превью параметров подарка.");
        int issue = NothingGift.TYPE_DEATH_GIRL.equals(previewType) ? 0 : (NothingGift.TYPE_YES_MEME.equals(previewType) ? 1 : 2);
        return new NothingGift(
                0L,
                previewType,
                NothingGift.defaultTitle(previewType),
                desc,
                issue,
                previewGlow,
                previewBg,
                previewPattern,
                "NothingGram",
                System.currentTimeMillis() / 1000L,
                true
        );
    }

    private void updatePreview() {
        NothingGift g = buildPreviewGift();
        previewTile.setGift(g);
        if (orbitPreviewView != null) orbitPreviewView.invalidate();
        previewMetaTv.setText(g.title + " · " + g.formattedIssue() + " · " + g.getRarityLabel());
        previewMetaTv.setTextColor(g.getRarityColor());
    }

    private void updateOrbitChips() {
        int cur = NothingGiftManager.getOrbitMode();
        for (int i = 0; i < orbitChips.length; i++) {
            styleChip(orbitChips[i], i == cur);
        }
    }

    private interface StrGet { String get(); }
    private interface StrSet { void set(String v); }

    private void addRowSelector(LinearLayout card, Context ctx, String label, String[] keys, String[] labels, StrGet getter, StrSet setter) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(NothingTheme.textMuted());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        tv.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(6));
        card.addView(tv);

        HorizontalScrollView hs = new HorizontalScrollView(ctx);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView[] views = new TextView[keys.length];
        for (int i = 0; i < keys.length; i++) {
            final String key = keys[i];
            TextView c = makeChip(ctx, labels[i], key.equals(getter.get()), 14);
            c.setOnClickListener(v -> {
                setter.set(key);
                for (int j = 0; j < keys.length; j++) {
                    styleChip(views[j], keys[j].equals(getter.get()));
                }
            });
            views[i] = c;
            row.addView(c, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 34, 0, 0, 6, 0));
        }
        hs.addView(row);
        card.addView(hs, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));
    }

    private LinearLayout makeCard(Context ctx) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(NothingTheme.card());
        bg.setStroke(AndroidUtilities.dp(1), NothingTheme.borderSubtle());
        bg.setCornerRadius(AndroidUtilities.dp(18));
        card.setBackground(bg);
        return card;
    }

    private void addSectionTitle(LinearLayout parent, Context ctx, String title) {
        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextColor(NothingTheme.COLOR_NOTHING_RED);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        tv.setTypeface(NothingTheme.getNdotFont());
        tv.setPadding(AndroidUtilities.dp(6), AndroidUtilities.dp(2), AndroidUtilities.dp(6), AndroidUtilities.dp(6));
        parent.addView(tv);
    }

    private TextView makeChip(Context ctx, String text, boolean active, int padDp) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        if (padDp > 0) {
            tv.setPadding(AndroidUtilities.dp(padDp), 0, AndroidUtilities.dp(padDp), 0);
        }
        styleChip(tv, active);
        return tv;
    }

    private void styleChip(TextView tv, boolean active) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(18));
        if (active) {
            bg.setColor(0x33D71921);
            bg.setStroke(AndroidUtilities.dp(1.2f), NothingTheme.COLOR_NOTHING_RED);
            tv.setTextColor(NothingTheme.isDarkMode() ? 0xFFFFFFFF : NothingTheme.COLOR_NOTHING_RED);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
        } else {
            bg.setColor(Color.TRANSPARENT);
            bg.setStroke(AndroidUtilities.dp(1), NothingTheme.borderSubtle());
            tv.setTextColor(NothingTheme.textMuted());
            tv.setTypeface(Typeface.DEFAULT);
        }
        tv.setBackground(bg);
    }
}
