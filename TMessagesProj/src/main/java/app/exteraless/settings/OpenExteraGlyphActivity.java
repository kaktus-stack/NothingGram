package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.messenger.LocaleController.formatString;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BulletinFactory;

import app.exteraless.glyph.GlyphConfig;
import app.exteraless.glyph.GlyphController;
import org.telegram.nothing.device.NothingDeviceManager;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;
import tw.nekomimi.nekogram.ui.cells.HeaderCell;

/**
 * Экран настроек «Nothing»: модель смартфона, синхронизация бейджей
 * и подсветка задней панели Nothing Glyph.
 */
public class OpenExteraGlyphActivity extends BaseNekoSettingsActivity {

    private int deviceHeaderRow;
    private int deviceModelRow;
    private int deviceShowBadgesRow;
    private int deviceDividerRow;

    private int glyphHeaderRow;
    private int glyphEnableRow;
    private int glyphNewMessageRow;
    private int glyphCallsRow;
    private int glyphRecordingRow;
    private int glyphScreenOffRow;
    private int glyphPreviewRow;
    private int notificationSoundsRow;
    private int glyphDividerRow;

    public OpenExteraGlyphActivity() {
        super();
    }

    @Override
    public boolean onFragmentCreate() {
        GlyphConfig.init();
        return super.onFragmentCreate();
    }

    @Override
    protected void updateRows() {
        super.updateRows();

        deviceHeaderRow = addRow("deviceHeader");
        deviceShowBadgesRow = addRow("deviceShowBadges");
        deviceModelRow = addRow("deviceModel");
        deviceDividerRow = addRow();

        glyphHeaderRow = addRow("glyphHeader");
        glyphEnableRow = addRow(GlyphConfig.enabled.getKey());
        glyphNewMessageRow = addRow(GlyphConfig.onNewMessage.getKey());
        glyphCallsRow = addRow(GlyphConfig.onCall.getKey());
        glyphRecordingRow = addRow(GlyphConfig.onRecording.getKey());
        glyphScreenOffRow = addRow(GlyphConfig.screenOffOnly.getKey());
        glyphPreviewRow = addRow("glyphPreview");
        notificationSoundsRow = addRow("notificationSounds");
        glyphDividerRow = addRow();
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.NothingPhoneHeader);
    }

    @Override
    public int getSearchGuid() {
        return 25000;
    }

    @Override
    public int getSearchIcon() {
        return R.drawable.deproko_baseline_lamp_filled_24;
    }

    @Override
    public String getSearchPrefix() {
        return "OEGlyph";
    }

    @Override
    protected String getKey() {
        return "exteraless_glyph";
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (position == deviceShowBadgesRow) {
            boolean enabled = !NothingDeviceManager.getInstance().isShowBadgesEnabled();
            NothingDeviceManager.getInstance().setShowBadgesEnabled(enabled);
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(enabled);
            }
            return;
        } else if (position == deviceModelRow) {
            if (getParentActivity() == null) {
                return;
            }
            NothingDeviceManager dm = NothingDeviceManager.getInstance();
            String detected = dm.detectDeviceModel();
            String autoLabel = getString(R.string.NothingDeviceBadgeAuto) + (detected != null ? " (" + NothingDeviceManager.getModelDisplayName(detected) + ")" : "");

            String[] allModels = NothingDeviceManager.ALL_MODELS;
            CharSequence[] items = new CharSequence[allModels.length + 1];
            items[0] = autoLabel;
            for (int i = 0; i < allModels.length; i++) {
                items[i + 1] = NothingDeviceManager.getModelDisplayName(allModels[i]);
            }

            AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
            builder.setTitle(getString(R.string.NothingDeviceBadgeTitle));
            builder.setItems(items, (dialog, which) -> {
                String chosenModel;
                if (which == 0) {
                    dm.setOverrideModel(null);
                    chosenModel = autoLabel;
                } else {
                    String modelKey = allModels[which - 1];
                    dm.setOverrideModel(modelKey);
                    chosenModel = NothingDeviceManager.getModelDisplayName(modelKey);
                }
                if (listAdapter != null) {
                    listAdapter.notifyItemChanged(position);
                }
                BulletinFactory.of(this).createSimpleBulletin(R.raw.done, formatString(R.string.NothingDeviceBadgeUpdated, chosenModel)).show();
            });
            builder.setNegativeButton(getString(R.string.Cancel), null);
            showDialog(builder.create());
            return;
        } else if (position == glyphEnableRow) {
            boolean enabled = GlyphConfig.enabled.toggleConfigBool();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(enabled);
            }
            if (enabled) {
                GlyphController.getInstance().init();
            } else {
                GlyphController.getInstance().shutdown();
            }
        } else if (position == glyphNewMessageRow) {
            boolean enabled = GlyphConfig.onNewMessage.toggleConfigBool();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(enabled);
            }
        } else if (position == glyphCallsRow) {
            boolean enabled = GlyphConfig.onCall.toggleConfigBool();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(enabled);
            }
        } else if (position == glyphRecordingRow) {
            boolean enabled = GlyphConfig.onRecording.toggleConfigBool();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(enabled);
            }
        } else if (position == glyphScreenOffRow) {
            boolean enabled = GlyphConfig.screenOffOnly.toggleConfigBool();
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(enabled);
            }
        } else if (position == glyphPreviewRow) {
            if (!GlyphController.getInstance().isSupported()) {
                BulletinFactory.of(this)
                        .createSimpleBulletin(R.raw.info, getString(R.string.OEGlyphUnsupported))
                        .show();
                return;
            }
            GlyphController.getInstance().preview();
        } else if (position == notificationSoundsRow) {
            android.os.Bundle args = new android.os.Bundle();
            args.putInt("type", org.telegram.messenger.NotificationsController.TYPE_PRIVATE);
            presentFragment(new org.telegram.ui.NotificationsSoundActivity(args));
        }
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            switch (holder.getItemViewType()) {
                case TYPE_HEADER: {
                    HeaderCell cell = (HeaderCell) holder.itemView;
                    if (position == deviceHeaderRow) {
                        cell.setText(getString(R.string.NothingDeviceBadgeTitle));
                    } else if (position == glyphHeaderRow) {
                        cell.setText(getString(R.string.OEGlyphTitle));
                    }
                    break;
                }
                case TYPE_SETTINGS: {
                    TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                    if (position == deviceModelRow) {
                        NothingDeviceManager dm = NothingDeviceManager.getInstance();
                        String override = dm.getOverrideModel();
                        String displayValue;
                        if (TextUtils.isEmpty(override)) {
                            String detected = dm.detectDeviceModel();
                            displayValue = getString(R.string.NothingDeviceBadgeAuto) + (detected != null ? " (" + NothingDeviceManager.getModelDisplayName(detected) + ")" : "");
                        } else {
                            displayValue = NothingDeviceManager.getModelDisplayName(override);
                        }
                        cell.setTextAndValue(getString(R.string.NothingDeviceBadgeTitle), displayValue, false);
                    }
                    break;
                }
                case TYPE_CHECK: {
                    TextCheckCell cell = (TextCheckCell) holder.itemView;
                    if (position == deviceShowBadgesRow) {
                        cell.setTextAndCheck(getString(R.string.NothingDeviceBadgeShow),
                                NothingDeviceManager.getInstance().isShowBadgesEnabled(), true);
                    } else if (position == glyphEnableRow) {
                        cell.setTextAndCheck(getString(R.string.OEGlyphEnable),
                                GlyphConfig.enabled(), true);
                    } else if (position == glyphNewMessageRow) {
                        cell.setTextAndCheck(getString(R.string.OEGlyphNewMessage),
                                GlyphConfig.onNewMessage(), true);
                    } else if (position == glyphCallsRow) {
                        cell.setTextAndCheck(getString(R.string.OEGlyphCalls),
                                GlyphConfig.onCall(), true);
                    } else if (position == glyphRecordingRow) {
                        cell.setTextAndCheck(getString(R.string.OEGlyphRecording),
                                GlyphConfig.onRecording(), true);
                    } else if (position == glyphScreenOffRow) {
                        cell.setTextAndCheck(getString(R.string.OEGlyphScreenOff),
                                GlyphConfig.screenOffOnly(), false);
                    }
                    break;
                }
                case TYPE_TEXT: {
                    TextCell cell = (TextCell) holder.itemView;
                    if (position == glyphPreviewRow) {
                        cell.setColors(Theme.key_windowBackgroundWhiteGrayIcon,
                                Theme.key_windowBackgroundWhiteBlackText);
                        cell.setTextAndIcon(getString(R.string.OEGlyphPreview),
                                R.drawable.deproko_baseline_lamp_filled_24, true);
                    } else if (position == notificationSoundsRow) {
                        cell.setColors(Theme.key_windowBackgroundWhiteGrayIcon,
                                Theme.key_windowBackgroundWhiteBlackText);
                        cell.setTextAndValue(getString(R.string.NothingNotificationSounds), "Oi!, Sharp, Swanny...", false);
                    }
                    break;
                }
                case TYPE_INFO_PRIVACY: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    if (position == deviceDividerRow) {
                        cell.setText(getString(R.string.NothingDeviceBadgeInfo));
                        cell.setBackground(Theme.getThemedDrawable(mContext,
                                R.drawable.greydivider, Theme.key_windowBackgroundGrayShadow));
                    } else if (position == glyphDividerRow) {
                        cell.setText(getString(R.string.OEGlyphInfo));
                        cell.setBackground(Theme.getThemedDrawable(mContext,
                                R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow));
                    }
                    break;
                }
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == deviceHeaderRow || position == glyphHeaderRow) {
                return TYPE_HEADER;
            } else if (position == deviceModelRow) {
                return TYPE_SETTINGS;
            } else if (position == deviceShowBadgesRow) {
                return TYPE_CHECK;
            } else if (position == glyphPreviewRow || position == notificationSoundsRow) {
                return TYPE_TEXT;
            } else if (position == deviceDividerRow || position == glyphDividerRow) {
                return TYPE_INFO_PRIVACY;
            }
            return TYPE_CHECK;
        }
    }
}
