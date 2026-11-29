package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;


import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.RecyclerListView;

import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;
import tw.nekomimi.nekogram.ui.cells.HeaderCell;

/**
 * Корневой экран раздела exteraless.
 * Структура повторяет настройки exteraGram: About-шапка + категории с иконками.
 * Открывается из главных настроек (SettingsActivity, id 102).
 */
public class OpenExteraSettingsActivity extends BaseNekoSettingsActivity {

    private static final int MENU_CLOUD = 1;
    private static final int MENU_SEARCH = 2;

    private static final int TYPE_ABOUT = 100;

    private int aboutRow;

    // Флаг временного скрытия сторонних настроек exteraless (для фильтрации нужного)
    private static final boolean SHOW_LEGACY_EXTERALESS_SETTINGS = false;

    private int categoriesHeaderRow;
    private int nothingRow;
    private int visualsRow;
    private int technicalRow;
    private int convenienceRow;
    private int ghostRow;
    private int aiRow;
    private int pluginsRow;
    private int sshRow;
    private int generalRow = -1;
    private int appearanceRow = -1;
    private int chatsRow = -1;
    private int otherRow = -1;
    private int categoriesDividerRow;

    private int linksHeaderRow;
    private int channelRow;
    private int pluginDocsRow;
    private int linksDividerRow;

    @Override
    protected void updateRows() {
        super.updateRows();

        aboutRow = addRow("about");

        categoriesHeaderRow = addRow("categoriesHeader");
        nothingRow = addRow("nothing");
        visualsRow = addRow("visuals");
        technicalRow = addRow("technical");
        convenienceRow = addRow("convenience");
        ghostRow = addRow("ghost");
        aiRow = addRow("ai");
        pluginsRow = addRow("plugins");
        sshRow = addRow("ssh");
        if (SHOW_LEGACY_EXTERALESS_SETTINGS) {
            generalRow = addRow("general");
            appearanceRow = addRow("appearance");
            chatsRow = addRow("chats");
            otherRow = addRow("other");
        } else {
            generalRow = appearanceRow = chatsRow = otherRow = -1;
        }
        categoriesDividerRow = addRow();

        linksHeaderRow = addRow("linksHeader");
        channelRow = addRow("channel");
        pluginDocsRow = addRow("pluginDocs");
        linksDividerRow = addRow();
    }

    /**
     * У экстеры корневой экран устроен так: actionBar не занимает места и прозрачен,
     * пока список не прокручен, поэтому логотип стоит выше (в 12.9.0 верх логотипа
     * y=242 при низе actionBar 283). Заголовок проявляется вместе с фоном шапки.
     */
    @Override
    public View createView(Context context) {
        View view = super.createView(context);
        getMessagesController().getContentSettings(null);
        if (actionBar != null && fragmentView instanceof android.widget.FrameLayout) {
            // 1:1 с MainPreferencesActivity.createView из 12.9.0.
            actionBar.setBackground(null);
            actionBar.setCastShadows(false);
            actionBar.setAddToContainer(false);
            if (actionBar.getTitleTextView() != null) {
                actionBar.getTitleTextView().setAlpha(0f);
            }
            ((android.widget.FrameLayout) fragmentView).addView(actionBar,
                    org.telegram.ui.Components.LayoutHelper.createFrame(
                            org.telegram.ui.Components.LayoutHelper.MATCH_PARENT,
                            org.telegram.ui.Components.LayoutHelper.WRAP_CONTENT,
                            android.view.Gravity.TOP));
        }
        if (actionBar != null) {
            final org.telegram.ui.ActionBar.ActionBarMenu menu = actionBar.createMenu();
            menu.addItem(MENU_SEARCH, R.drawable.outline_header_search, getResourceProvider());
            menu.addItem(MENU_CLOUD, R.drawable.cloud_sync, getResourceProvider());
            actionBar.setActionBarMenuOnItemClick(new org.telegram.ui.ActionBar.ActionBar.ActionBarMenuOnItemClick() {
                @Override
                public void onItemClick(int id) {
                    if (id == -1) {
                        finishFragment();
                    } else if (id == MENU_CLOUD) {
                        presentFragment(new OpenExteraCloudActivity());
                    } else if (id == MENU_SEARCH) {
                        showSettingsSearchDialog();
                    }
                }
            });
        }
        return view;
    }

    /**
     * Базовый класс в onInsets обнуляет верхний отступ списка. Нам он нужен: actionBar
     * прозрачный и не занимает места, поэтому без отступа контент уезжает под строку
     * состояния и логотип срезает.
     */
    /**
     * У экстеры на корневом экране адаптивный фон НЕ включается вовсе:
     * {@code BasePreferencesActivity.createView} вызывает {@code setAdaptiveBackground}
     * только при {@code !hasHeaderCell()}, а у {@code MainPreferencesActivity}
     * {@code hasHeaderCell()} возвращает true. Шапка остаётся прозрачной всегда,
     * заголовок не проявляется даже при прокрутке.
     */
    @Override
    protected void setupAdaptiveBackground() {
    }

    /** Блюр-подложка NagramX закрывает верх логотипа; у экстеры её нет. */
    @Override
    protected boolean needActionBarBlur() {
        return false;
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        if (listView != null) {
            listView.setPadding(0, top, 0, bottom);
            listView.setClipToPadding(false);
        }
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.OpenExtera);
    }

    @Override
    public int getSearchGuid() {
        return 24000;
    }

    @Override
    public int getSearchIcon() {
        return R.drawable.msg_settings_old;
    }

    @Override
    public String getSearchPrefix() {
        return "OpenExtera";
    }

    @Override
    protected String getKey() {
        return "exteraless";
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (position == nothingRow) {
            presentFragment(new OpenExteraGlyphActivity());
        } else if (position == visualsRow) {
            presentFragment(new org.telegram.nothing.visuals.NothingVisualsActivity());
        } else if (position == technicalRow) {
            presentFragment(new org.telegram.nothing.technical.NothingTechnicalActivity());
        } else if (position == convenienceRow) {
            presentFragment(new org.telegram.nothing.convenience.NothingConvenienceActivity());
        } else if (position == ghostRow) {
            presentFragment(new OpenExteraAyuMomentsActivity());
        } else if (position == aiRow) {
            presentFragment(new org.telegram.nothing.ai.NothingAiSettingsActivity());
        } else if (position == pluginsRow) {
            presentFragment(new org.telegram.nothing.plugins.ui.NothingPluginsActivity());
        } else if (position == sshRow) {
            presentFragment(new org.telegram.nothing.ssh.NothingSshActivity());
        } else if (position == generalRow) {
            presentFragment(new OpenExteraGeneralActivity());
        } else if (position == appearanceRow) {
            presentFragment(new OpenExteraAppearanceActivity());
        } else if (position == chatsRow) {
            presentFragment(new OpenExteraChatsActivity());
        } else if (position == otherRow) {
            presentFragment(new OpenExteraOtherActivity());
        } else if (position == channelRow) {
            getMessagesController().openByUserName("NothingGram_off", this, 1);
        } else if (position == pluginDocsRow) {
            presentFragment(new org.telegram.nothing.plugins.ui.NothingPluginDocsActivity());
        }
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            if (viewType == TYPE_ABOUT) {
                AboutHeaderCell view = new AboutHeaderCell(mContext);
                view.setOnLogoClickListener(v -> org.telegram.nothing.updates.NothingUpdateController.checkVersion(getParentActivity(), true));
                view.setOnMascotClickListener(v -> presentFragment(new org.telegram.nothing.ai.NothingMascotChatActivity()));
                // У экстеры шапка лежит на фоне окна, а не в карточке-секции.
                view.setTag(RecyclerListView.TAG_NOT_SECTION);
                view.setLayoutParams(new RecyclerView.LayoutParams(
                        RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
                return new RecyclerListView.Holder(view);
            }
            return super.onCreateViewHolder(parent, viewType);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            switch (holder.getItemViewType()) {
                case TYPE_HEADER: {
                    HeaderCell cell = (HeaderCell) holder.itemView;
                    if (position == categoriesHeaderRow) {
                        cell.setText(getString(R.string.OpenExteraCategories));
                    } else if (position == linksHeaderRow) {
                        cell.setText(getString(R.string.OpenExteraLinks));
                    }
                    break;
                }
                case TYPE_TEXT: {
                    TextCell cell = (TextCell) holder.itemView;
                    if (position == nothingRow) {
                        cell.setTextAndValueAndIcon(getString(R.string.NothingPhoneHeader),
                                org.telegram.nothing.device.NothingDeviceManager.getModelDisplayName(
                                        org.telegram.nothing.device.NothingDeviceManager.getInstance().getEffectiveModel()
                                ),
                                R.drawable.deproko_baseline_lamp_filled_24, true);
                    } else if (position == visualsRow) {
                        boolean snowOn = org.telegram.nothing.visuals.NothingVisualsConfig.isSnowflakesEnabled();
                        boolean blurOn = org.telegram.nothing.visuals.NothingVisualsConfig.isMotionBlurEnabled();
                        String visInfo;
                        if (blurOn && snowOn) {
                            visInfo = org.telegram.nothing.NothingLocale.tr("Blur + Snow", "Блюр + Частицы");
                        } else if (blurOn) {
                            visInfo = org.telegram.nothing.NothingLocale.tr("Motion Blur", "Motion Blur");
                        } else {
                            visInfo = org.telegram.nothing.NothingLocale.tr(snowOn ? "Particles on" : "Off", snowOn ? "Частицы вкл." : "Выкл.");
                        }
                        cell.setTextAndValueAndIcon(org.telegram.nothing.NothingLocale.tr("Visuals", "Визуалы"), visInfo, R.drawable.msg_theme, true);
                    } else if (position == technicalRow) {
                        int dl = app.exteraless.general.GeneralConfig.INSTANCE.downloadSpeedBoost();
                        String dlStr = dl == 2 ? org.telegram.nothing.NothingLocale.tr("Ultra", "Ультра") : (dl == 1 ? org.telegram.nothing.NothingLocale.tr("Fast", "Быстро") : org.telegram.nothing.NothingLocale.tr("Standard", "Стандарт"));
                        cell.setTextAndValueAndIcon(org.telegram.nothing.NothingLocale.tr("Technical", "Технические"), dlStr, R.drawable.msg_settings_old, true);
                    } else if (position == convenienceRow) {
                        boolean autoOn = org.telegram.nothing.convenience.NothingConvenienceConfig.isAutoResponderEnabled();
                        String autoResp = org.telegram.nothing.NothingLocale.tr(autoOn ? "On" : "Off", autoOn ? "Вкл." : "Выкл.");
                        cell.setTextAndValueAndIcon(org.telegram.nothing.NothingLocale.tr("Convenience", "Удобство"), autoResp, R.drawable.deproko_baseline_send_24, true);
                    } else if (position == ghostRow) {
                        boolean ghostOn = tw.nekomimi.nekogram.NekoConfig.isGhostModeActive();
                        String ghostStatus = org.telegram.nothing.NothingLocale.tr(ghostOn ? "On" : "Off", ghostOn ? "Вкл." : "Выкл.");
                        cell.setTextAndValueAndIcon(org.telegram.nothing.NothingLocale.tr("Ghost & Preservation", "Призрак и сохранение"), ghostStatus, R.drawable.ayu_ghost, true);
                    } else if (position == aiRow) {
                        int preset = xyz.nextalone.nagram.NaConfig.INSTANCE.getLlmProviderPreset().Int();
                        cell.setTextAndValueAndIcon(getString(R.string.NothingAiFeatures),
                                tw.nekomimi.nekogram.llm.LlmConfig.getEffectiveModelName(preset),
                                R.drawable.msg_bot, true);
                    } else if (position == pluginsRow) {
                        cell.setTextAndIcon(getString(R.string.NothingPlugins), R.drawable.msg_plugins, false);
                    } else if (position == sshRow) {
                        int count = org.telegram.nothing.ssh.NothingSshConfig.getProfilesCount();
                        String sub = count > 0 ? (count + " " + org.telegram.nothing.NothingLocale.tr("hosts", "хостов")) : org.telegram.nothing.NothingLocale.tr("Local client", "Локальный");
                        cell.setTextAndValueAndIcon(org.telegram.nothing.NothingLocale.tr("SSH Terminal", "SSH Терминал"), sub, R.drawable.baseline_code_24, false);
                    } else if (position == generalRow) {
                        cell.setTextAndIcon(getString(R.string.OpenExteraGeneral), R.drawable.msg_media, true);
                    } else if (position == appearanceRow) {
                        cell.setTextAndIcon(getString(R.string.OpenExteraAppearance), R.drawable.msg_theme, true);
                    } else if (position == chatsRow) {
                        cell.setTextAndIcon(getString(R.string.OpenExteraChats), R.drawable.msg_discussion, true);
                    } else if (position == otherRow) {
                        cell.setTextAndIcon(getString(R.string.OpenExteraOther), R.drawable.msg_fave, false);
                    } else if (position == channelRow) {
                        cell.setTextAndValueAndIcon(getString(R.string.ProfileChannel),
                                "@NothingGram_off", R.drawable.msg_channel, true);
                    } else if (position == pluginDocsRow) {
                        cell.setTextAndValueAndIcon(getString(R.string.NothingPluginDocs),
                                "GitHub", R.drawable.msg_help, false);
                    }
                    // ВАЖНО: только после setTextAndIcon* — они сбрасывают imageLeft в 16dp.
                    // Метрики сняты с 12.9.0 (420 dpi): иконка 88px от края экрана, текст 219px,
                    // то есть 21dp и 71dp вместо дефолтных 16dp и 58dp.
                    cell.setImageLeft(21);
                    cell.setOffsetFromImage(71);
                    break;
                }
            }
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return holder.getItemViewType() == TYPE_TEXT;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == aboutRow) {
                return TYPE_ABOUT;
            } else if (position == categoriesHeaderRow || position == linksHeaderRow) {
                return TYPE_HEADER;
            } else if (position == categoriesDividerRow || position == linksDividerRow) {
                return TYPE_SHADOW;
            }
            return TYPE_TEXT;
        }
    }
}
