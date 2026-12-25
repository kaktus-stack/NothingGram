package org.telegram.nothing.player;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.security.NothingSecurityConfig;
import org.telegram.nothing.settings.NothingBadgeHelper;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.MainTabsActivity;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;

import app.exteraless.appearance.MainTabsUiHelper;
import app.exteraless.player.CoverImage;
import app.exteraless.player.Md3Player;
import app.exteraless.player.PlayerSheet;

/**
 * NothingGram Music Tab: local device library integrated seamlessly with
 * Telegram's MediaController, PlayerMiniView, and MD3 Expressive PlayerSheet.
 */
public class NothingMusicTabFragment extends BaseFragment implements MainTabsActivity.TabFragmentDelegate, NotificationCenter.NotificationCenterDelegate {

    private static final int MENU_RESCAN = 1;
    private static final int MENU_STYLE = 2;

    private boolean hasMainTabs;
    private RecyclerListView listView;
    private LinearLayoutManager layoutManager;
    private TracksAdapter adapter;

    private LinearLayout permissionCard;
    private EditText searchInput;
    private ImageView searchClear;
    private LinearLayout folderChipsRow;
    private TextView nowTitleView;
    private TextView nowSubtitleView;
    private CoverImage nowCover;
    private ImageView nowPlayBtn;
    private View nowProgressFill;
    private FrameLayout nowProgressTrack;
    private TextView countBadgeView;

    private final ArrayList<NothingLocalMusicController.LocalTrack> allTracks = new ArrayList<>();
    private final ArrayList<NothingLocalMusicController.LocalTrack> filteredTracks = new ArrayList<>();
    private final ArrayList<String> folders = new ArrayList<>();

    private String selectedFolder = "";
    private String searchQuery = "";
    private boolean hasPermission = true;
    private int currentBottomInset;

    public NothingMusicTabFragment() {
        super();
    }

    public NothingMusicTabFragment(Bundle args) {
        super(args);
    }

    @Override
    public boolean onFragmentCreate() {
        if (arguments != null) {
            hasMainTabs = arguments.getBoolean("hasMainTabs", false);
        }
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.messagePlayingDidStart);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.messagePlayingDidReset);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.messagePlayingDidStart);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.messagePlayingDidReset);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        super.onFragmentDestroy();
    }

    @Override
    public boolean isSwipeBackEnabled(android.view.MotionEvent event) {
        return !hasMainTabs;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public View createView(Context context) {
        hasOwnBackground = true;
        if (!hasMainTabs) {
            actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        }
        actionBar.setTitle(NothingLocale.tr("Music", "Музыка"));
        org.telegram.nothing.security.NothingSecurityConfig.isDarkTheme();
        actionBar.setBackgroundColor(NothingTheme.bg());
        actionBar.setTitleColor(NothingTheme.textPrimary());
        actionBar.setItemsColor(NothingTheme.textPrimary(), false);
        actionBar.setCastShadows(false);
        if (actionBar.getTitleTextView() != null) {
            actionBar.getTitleTextView().setTypeface(NothingTheme.getNdotFont());
        }

        ActionBarMenu menu = actionBar.createMenu();
        menu.addItem(MENU_RESCAN, R.drawable.msg_retry_solar);
        menu.addItem(MENU_STYLE, R.drawable.msg_theme);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_RESCAN) {
                    reloadTracks(true);
                } else if (id == MENU_STYLE) {
                    PlayerSheet.openStyleEditor(NothingMusicTabFragment.this);
                }
            }
        });

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(NothingTheme.bg());

        // 1. Header Deck + Now Playing Card
        root.addView(buildHeaderSection(context), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // 2. Permission Card (shown only when storage permission missing)
        permissionCard = buildPermissionCard(context);
        permissionCard.setVisibility(View.GONE);
        root.addView(permissionCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 4, 14, 8));

        // 3. Local Music List
        listView = new RecyclerListView(context);
        layoutManager = new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false);
        listView.setLayoutManager(layoutManager);
        listView.setClipToPadding(false);
        listView.setAdapter(adapter = new TracksAdapter(context));
        listView.setOnItemClickListener((view, position) -> {
            if (position < 0 || position >= filteredTracks.size()) {
                return;
            }
            AndroidUtilities.hideKeyboard(searchInput);
            NothingLocalMusicController.LocalTrack clicked = filteredTracks.get(position);
            NothingLocalMusicController.playTracks(filteredTracks, clicked, false);
            updateNowPlayingCard();
            if (adapter != null) {
                adapter.notifyDataSetChanged();
            }
        });
        listView.setOnItemLongClickListener((view, position) -> {
            if (position < 0 || position >= filteredTracks.size()) {
                return false;
            }
            NothingLocalMusicController.LocalTrack clicked = filteredTracks.get(position);
            NothingLocalMusicController.playTracks(filteredTracks, clicked, false);
            Md3Player.open(this, null);
            return true;
        });
        applyListBottomPadding();
        root.addView(listView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        fragmentView = root;
        reloadTracks(false);
        updateNowPlayingCard();
        return fragmentView;
    }

    private View buildHeaderSection(Context context) {
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(14), dp(8), dp(14), dp(6));

        // Now Playing Deck
        LinearLayout deck = new LinearLayout(context);
        deck.setOrientation(LinearLayout.VERTICAL);
        deck.setBackground(makeCardBg(20, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(true)));
        deck.setPadding(dp(12), dp(12), dp(12), dp(10));
        deck.setOnClickListener(v -> {
            MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
            if (playing != null && playing.isMusic()) {
                Md3Player.open(this, null);
            } else if (!filteredTracks.isEmpty()) {
                NothingLocalMusicController.playTracks(filteredTracks, filteredTracks.get(0), true);
            }
        });

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        nowCover = new CoverImage(context, 20);
        nowCover.setRadius(dp(12));
        nowCover.setColors(NothingTheme.pillBg(), NothingTheme.COLOR_NOTHING_RED);
        row.addView(nowCover, LayoutHelper.createLinear(46, 46, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        LinearLayout infoCol = new LinearLayout(context);
        infoCol.setOrientation(LinearLayout.VERTICAL);

        LinearLayout topTitleRow = new LinearLayout(context);
        topTitleRow.setOrientation(LinearLayout.HORIZONTAL);
        topTitleRow.setGravity(Gravity.CENTER_VERTICAL);

        nowTitleView = new TextView(context);
        nowTitleView.setTypeface(NothingTheme.getNtypeFont());
        nowTitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        nowTitleView.setTextColor(NothingTheme.textPrimary());
        nowTitleView.setSingleLine(true);
        nowTitleView.setEllipsize(TextUtils.TruncateAt.END);
        topTitleRow.addView(nowTitleView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        if (NothingBadgeHelper.isNew(NothingBadgeHelper.KEY_LOCAL_MUSIC_TAB)) {
            topTitleRow.addView(NothingBadgeHelper.createNewPill(context), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 6, 0, 0, 0));
        }
        infoCol.addView(topTitleRow);

        nowSubtitleView = new TextView(context);
        nowSubtitleView.setTypeface(NothingTheme.getSecondaryFont());
        nowSubtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
        nowSubtitleView.setTextColor(NothingTheme.textMuted());
        nowSubtitleView.setSingleLine(true);
        nowSubtitleView.setEllipsize(TextUtils.TruncateAt.END);
        infoCol.addView(nowSubtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        row.addView(infoCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));

        // Shuffle quick button
        ImageView shuffleBtn = new ImageView(context);
        shuffleBtn.setImageResource(R.drawable.filled_poll_shuffle_24);
        shuffleBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        shuffleBtn.setColorFilter(NothingTheme.textMuted(), PorterDuff.Mode.SRC_IN);
        shuffleBtn.setBackground(makeCardBg(14, NothingSecurityConfig.getPortalPillColor(), NothingSecurityConfig.getPortalBorderColor(false)));
        shuffleBtn.setPadding(dp(8), dp(8), dp(8), dp(8));
        shuffleBtn.setOnClickListener(v -> NothingLocalMusicController.playTracks(filteredTracks.isEmpty() ? allTracks : filteredTracks, null, true));
        row.addView(shuffleBtn, LayoutHelper.createLinear(36, 36, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

        // Play / Pause button
        nowPlayBtn = new ImageView(context);
        nowPlayBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        nowPlayBtn.setColorFilter(NothingTheme.COLOR_PURE_WHITE, PorterDuff.Mode.SRC_IN);
        nowPlayBtn.setBackground(makeCardBg(16, NothingTheme.COLOR_NOTHING_RED, NothingTheme.COLOR_NOTHING_RED));
        nowPlayBtn.setPadding(dp(9), dp(9), dp(9), dp(9));
        nowPlayBtn.setOnClickListener(v -> {
            MediaController mc = MediaController.getInstance();
            MessageObject playing = mc.getPlayingMessageObject();
            if (playing != null && playing.isMusic()) {
                if (mc.isMessagePaused()) {
                    mc.playMessage(playing);
                } else {
                    mc.pauseMessage(playing);
                }
            } else if (!filteredTracks.isEmpty()) {
                NothingLocalMusicController.playTracks(filteredTracks, filteredTracks.get(0), false);
            }
            updateNowPlayingCard();
        });
        row.addView(nowPlayBtn, LayoutHelper.createLinear(38, 38, Gravity.CENTER_VERTICAL));
        deck.addView(row);

        // Mini progress track
        nowProgressTrack = new FrameLayout(context);
        nowProgressTrack.setBackgroundColor(NothingTheme.divider());
        nowProgressFill = new View(context);
        nowProgressFill.setBackgroundColor(NothingTheme.COLOR_NOTHING_RED);
        nowProgressTrack.addView(nowProgressFill, LayoutHelper.createFrame(0, LayoutHelper.MATCH_PARENT));
        deck.addView(nowProgressTrack, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 3, 0, 10, 0, 0));

        header.addView(deck, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        // Search + Count Row
        LinearLayout searchRow = new LinearLayout(context);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(dp(12), dp(2), dp(8), dp(2));
        searchRow.setBackground(makeCardBg(18, NothingSecurityConfig.getPortalSearchColor(), NothingSecurityConfig.getPortalBorderColor(false)));

        ImageView searchIcon = new ImageView(context);
        searchIcon.setImageResource(R.drawable.outline_header_search);
        searchIcon.setColorFilter(NothingTheme.textMuted(), PorterDuff.Mode.SRC_IN);
        searchRow.addView(searchIcon, LayoutHelper.createLinear(18, 18, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

        searchInput = new EditText(context);
        searchInput.setBackground(null);
        searchInput.setHint(NothingLocale.tr("Filter device music, artist, album...", "Поиск трека, исполнителя или папки..."));
        searchInput.setHintTextColor(0xFF6B6B72);
        searchInput.setTextColor(NothingTheme.textPrimary());
        searchInput.setTypeface(NothingTheme.getNtypeFont());
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                searchQuery = s == null ? "" : s.toString().trim();
                if (searchClear != null) {
                    searchClear.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                }
                applyFilters();
            }
        });
        searchRow.addView(searchInput, LayoutHelper.createLinear(0, 38, 1f));

        countBadgeView = new TextView(context);
        countBadgeView.setTypeface(NothingTheme.getNdotFont());
        countBadgeView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f);
        countBadgeView.setTextColor(NothingTheme.textMuted());
        searchRow.addView(countBadgeView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 4, 0, 4, 0));

        searchClear = new ImageView(context);
        searchClear.setImageResource(R.drawable.msg_close);
        searchClear.setColorFilter(NothingTheme.COLOR_NOTHING_RED, PorterDuff.Mode.SRC_IN);
        searchClear.setVisibility(View.GONE);
        searchClear.setOnClickListener(v -> searchInput.setText(""));
        searchRow.addView(searchClear, LayoutHelper.createLinear(24, 24, Gravity.CENTER_VERTICAL, 2, 0, 2, 0));

        header.addView(searchRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        // Folder Filter Strip
        android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(context);
        hsv.setHorizontalScrollBarEnabled(false);
        folderChipsRow = new LinearLayout(context);
        folderChipsRow.setOrientation(LinearLayout.HORIZONTAL);
        hsv.addView(folderChipsRow);
        header.addView(hsv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        return header;
    }

    private LinearLayout buildPermissionCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeCardBg(20, NothingSecurityConfig.getPortalCardColor(), NothingSecurityConfig.getPortalBorderColor(true)));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));

        TextView title = new TextView(context);
        title.setText(NothingLocale.tr("DEVICE AUDIO ACCESS REQUIRED", "НУЖЕН ДОСТУП К АУДИО УСТРОЙСТВА"));
        title.setTypeface(NothingTheme.getNdotFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        title.setTextColor(NothingTheme.textPrimary());
        card.addView(title);

        TextView sub = new TextView(context);
        sub.setText(NothingLocale.tr(
                "Allow access to scan MP3 / FLAC / M4A / OGG tracks from phone storage and play them with MD3 Nothing Player.",
                "Разрешите доступ к аудиофайлам, чтобы слушать музыку с памяти телефона прямо в плеере NothingGram."));
        sub.setTypeface(NothingTheme.getSecondaryFont());
        sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        sub.setTextColor(NothingTheme.textMuted());
        card.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 14));

        TextView grant = new TextView(context);
        grant.setText(NothingLocale.tr("GRANT AUDIO PERMISSION", "ВЫДАТЬ ДОСТУП К МУЗЫКЕ"));
        grant.setTypeface(NothingTheme.getNdotFont());
        grant.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
        grant.setTextColor(0xFFFFFFFF);
        grant.setGravity(Gravity.CENTER);
        grant.setBackground(makeCardBg(14, NothingTheme.COLOR_NOTHING_RED, NothingTheme.COLOR_NOTHING_RED));
        grant.setPadding(dp(14), dp(10), dp(14), dp(10));
        grant.setOnClickListener(v -> NothingLocalMusicController.requestAudioPermission(getParentActivity()));
        card.addView(grant, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 42));

        return card;
    }

    private void reloadTracks(boolean forceRefresh) {
        NothingLocalMusicController.loadTracksAsync(currentAccount, forceRefresh, (tracks, permGranted) -> {
            hasPermission = permGranted;
            allTracks.clear();
            allTracks.addAll(tracks);

            LinkedHashSet<String> folderSet = new LinkedHashSet<>();
            for (int i = 0; i < allTracks.size(); i++) {
                String f = allTracks.get(i).folder;
                if (!TextUtils.isEmpty(f)) {
                    folderSet.add(f);
                }
            }
            folders.clear();
            folders.add(""); // All
            folders.addAll(folderSet);
            if (!folders.contains(selectedFolder)) {
                selectedFolder = "";
            }

            if (permissionCard != null) {
                permissionCard.setVisibility(hasPermission ? View.GONE : View.VISIBLE);
            }
            rebuildFolderChips();
            applyFilters();
            updateNowPlayingCard();
        });
    }

    private void rebuildFolderChips() {
        if (folderChipsRow == null || getParentActivity() == null) {
            return;
        }
        Context ctx = getParentActivity();
        folderChipsRow.removeAllViews();
        for (int i = 0; i < folders.size(); i++) {
            final String folder = folders.get(i);
            boolean active = TextUtils.equals(selectedFolder, folder);
            TextView chip = new TextView(ctx);
            chip.setText(TextUtils.isEmpty(folder) ? NothingLocale.tr("All Device", "Вся музыка") : folder);
            chip.setTypeface(NothingTheme.getNtypeFont());
            chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
            chip.setTextColor(active ? 0xFFFFFFFF : NothingTheme.textMuted());
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            chip.setBackground(makeCardBg(14,
                    active ? NothingTheme.COLOR_NOTHING_RED : NothingSecurityConfig.getPortalPillColor(),
                    active ? NothingTheme.COLOR_NOTHING_RED : NothingSecurityConfig.getPortalBorderColor(false)));
            chip.setOnClickListener(v -> {
                selectedFolder = folder;
                rebuildFolderChips();
                applyFilters();
            });
            folderChipsRow.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));
        }
    }

    private void applyFilters() {
        filteredTracks.clear();
        String lower = searchQuery.toLowerCase(Locale.getDefault());
        for (int i = 0; i < allTracks.size(); i++) {
            NothingLocalMusicController.LocalTrack t = allTracks.get(i);
            if (!TextUtils.isEmpty(selectedFolder) && !TextUtils.equals(selectedFolder, t.folder)) {
                continue;
            }
            if (!lower.isEmpty()) {
                boolean match = (t.title != null && t.title.toLowerCase(Locale.getDefault()).contains(lower))
                        || (t.artist != null && t.artist.toLowerCase(Locale.getDefault()).contains(lower))
                        || (t.album != null && t.album.toLowerCase(Locale.getDefault()).contains(lower))
                        || (t.folder != null && t.folder.toLowerCase(Locale.getDefault()).contains(lower));
                if (!match) {
                    continue;
                }
            }
            filteredTracks.add(t);
        }
        if (countBadgeView != null) {
            countBadgeView.setText(String.valueOf(filteredTracks.size()));
        }
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private void updateNowPlayingCard() {
        if (nowTitleView == null) {
            return;
        }
        MediaController mc = MediaController.getInstance();
        MessageObject playing = mc.getPlayingMessageObject();
        boolean isMusic = playing != null && playing.isMusic();
        boolean paused = !isMusic || mc.isMessagePaused();

        if (isMusic) {
            String t = playing.getMusicTitle();
            String a = playing.getMusicAuthor();
            nowTitleView.setText(!TextUtils.isEmpty(t) ? t : NothingLocale.tr("Playing Track", "Воспроизведение"));
            nowSubtitleView.setText(!TextUtils.isEmpty(a) ? a : NothingLocale.tr("Tap to expand MD3 Player", "Нажмите для открытия MD3 плеера"));
            nowCover.setMessage(playing);
            nowPlayBtn.setImageResource(paused ? R.drawable.baseline_play_arrow_36_white : R.drawable.baseline_pause_36_white);
            updateProgressFill(playing.audioProgress);
        } else {
            nowTitleView.setText(NothingLocale.tr("NothingGram Music Deck", "Музыкальный плеер NothingGram"));
            nowSubtitleView.setText(allTracks.isEmpty()
                    ? NothingLocale.tr("Tap to scan or grant audio access", "Треки устройства появятся здесь")
                    : (allTracks.size() + " " + NothingLocale.tr("local tracks ready", "треков на устройстве")));
            nowCover.setMessage(null);
            nowPlayBtn.setImageResource(R.drawable.baseline_play_arrow_36_white);
            updateProgressFill(0f);
        }
    }

    private void updateProgressFill(float progress) {
        if (nowProgressFill == null || nowProgressTrack == null) {
            return;
        }
        float p = Math.max(0f, Math.min(1f, progress));
        int trackW = nowProgressTrack.getWidth();
        ViewGroup.LayoutParams lp = nowProgressFill.getLayoutParams();
        int targetW = trackW > 0 ? Math.round(trackW * p) : 0;
        if (lp != null && lp.width != targetW) {
            lp.width = targetW;
            nowProgressFill.setLayoutParams(lp);
        }
    }

    private void applyListBottomPadding() {
        if (listView == null) {
            return;
        }
        int tabsOffset = hasMainTabs ? dp(MainTabsUiHelper.getTabsViewHeightDp() + 72) : dp(72);
        listView.setPadding(dp(12), dp(4), dp(12), currentBottomInset + tabsOffset);
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        currentBottomInset = bottom;
        applyListBottomPadding();
    }

    @Override
    public void onParentScrollToTop() {
        if (layoutManager != null) {
            layoutManager.scrollToPositionWithOffset(0, 0);
        }
    }

    @Override
    public void onRequestPermissionsResultFragment(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResultFragment(requestCode, permissions, grantResults);
        if (requestCode == NothingLocalMusicController.REQUEST_CODE_AUDIO_PERMISSION) {
            boolean granted = grantResults != null && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                reloadTracks(true);
            }
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.messagePlayingDidStart
                || id == NotificationCenter.messagePlayingPlayStateChanged
                || id == NotificationCenter.messagePlayingDidReset) {
            updateNowPlayingCard();
            if (adapter != null) {
                adapter.notifyDataSetChanged();
            }
        } else if (id == NotificationCenter.messagePlayingProgressDidChanged) {
            MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
            if (playing != null && playing.isMusic()) {
                updateProgressFill(playing.audioProgress);
            }
        }
    }

    private static GradientDrawable makeCardBg(int radiusDp, int fill, int stroke) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(dp(radiusDp));
        gd.setColor(fill);
        gd.setStroke(dp(1), stroke);
        return gd;
    }

    private class TracksAdapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        TracksAdapter(Context context) {
            this.context = context;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return true;
        }

        @Override
        public int getItemCount() {
            return filteredTracks.size();
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            TrackCell cell = new TrackCell(context);
            cell.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(cell);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            TrackCell cell = (TrackCell) holder.itemView;
            NothingLocalMusicController.LocalTrack track = filteredTracks.get(position);
            cell.bind(track);
        }
    }

    private static class TrackCell extends LinearLayout {
        private final CoverImage cover;
        private final TextView titleTv;
        private final TextView artistTv;
        private final TextView durationTv;
        private NothingLocalMusicController.LocalTrack boundTrack;

        TrackCell(Context context) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(10), dp(8), dp(10), dp(8));

            cover = new CoverImage(context, 16);
            cover.setRadius(dp(10));
            cover.setColors(NothingTheme.pillBg(), NothingTheme.textMuted());
            addView(cover, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

            LinearLayout col = new LinearLayout(context);
            col.setOrientation(VERTICAL);

            titleTv = new TextView(context);
            titleTv.setTypeface(NothingTheme.getNtypeFont());
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
            titleTv.setSingleLine(true);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(titleTv);

            artistTv = new TextView(context);
            artistTv.setTypeface(NothingTheme.getSecondaryFont());
            artistTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
            artistTv.setTextColor(NothingTheme.textMuted());
            artistTv.setSingleLine(true);
            artistTv.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(artistTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

            addView(col, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));

            durationTv = new TextView(context);
            durationTv.setTypeface(NothingTheme.getNdotFont());
            durationTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f);
            addView(durationTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        }

        void bind(NothingLocalMusicController.LocalTrack track) {
            boundTrack = track;
            MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
            boolean active = playing != null && track.messageObject != null && playing.getId() == track.messageObject.getId();

            setBackground(makeCardBg(14,
                    active ? (NothingTheme.isDarkMode()
                            ? (NothingSecurityConfig.isPureAmoledPortal() ? 0xFF000000 : 0xFF141013)
                            : 0x1AD71921) : Color.TRANSPARENT,
                    active ? NothingTheme.COLOR_NOTHING_RED : Color.TRANSPARENT));

            titleTv.setText(track.title);
            titleTv.setTextColor(active ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.textPrimary());
            artistTv.setText(track.artist + " · " + track.album);
            int mins = track.durationSec / 60;
            int secs = track.durationSec % 60;
            durationTv.setText(String.format(Locale.US, "%d:%02d", mins, secs));
            durationTv.setTextColor(active ? NothingTheme.COLOR_NOTHING_RED : NothingTheme.textMuted());

            cover.setMessage(track.messageObject);
            if (NothingLocalMusicController.getCachedCover(track.path) == null) {
                NothingLocalMusicController.loadCoverAsync(track, () -> {
                    if (boundTrack == track) {
                        cover.setMessage(track.messageObject);
                    }
                });
            }
        }
    }
}
