package org.telegram.nothing.device;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

public class NothingDeviceBottomSheet {

    public static void show(BaseFragment fragment, long userId) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        Context context = fragment.getParentActivity();
        NothingDeviceManager dm = NothingDeviceManager.getInstance();
        int account = UserConfig.selectedAccount;
        long myUserId = UserConfig.getInstance(account).getClientUserId();
        boolean isSelf = (userId <= 0 || userId == myUserId);

        String modelKey = isSelf ? dm.getEffectiveModel() : dm.getDeviceForUser(userId);
        if (TextUtils.isEmpty(modelKey)) {
            modelKey = dm.getEffectiveModel();
        }
        if (TextUtils.isEmpty(modelKey)) {
            return;
        }

        TLRPC.User user = (!isSelf && userId > 0) ? MessagesController.getInstance(account).getUser(userId) : null;
        String name = user != null ? UserObject.getUserName(user) : "Пользователь";
        String modelName = NothingDeviceManager.getModelDisplayName(modelKey);

        BottomSheet.Builder builder = new BottomSheet.Builder(context, false, fragment.getResourceProvider());

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER_HORIZONTAL);
        container.setPadding(dp(20), dp(16), dp(20), dp(20));

        // Drag handle
        View handle = new View(context);
        handle.setBackground(Theme.createRoundRectDrawable(dp(2), Theme.getColor(Theme.key_sheet_scrollUp, fragment.getResourceProvider())));
        container.addView(handle, LayoutHelper.createLinear(36, 4, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16));

        // Title: "[Имя] использует Nothing Phone (3a)" or "Вы используете Nothing Phone (3a)"
        TextView titleView = new TextView(context);
        if (isSelf) {
            titleView.setText(formatString(R.string.NothingDeviceSheetTitleSelf, modelName));
        } else {
            titleView.setText(formatString(R.string.NothingDeviceSheetTitle, name, modelName));
        }
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 19);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setGravity(Gravity.CENTER);
        titleView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, fragment.getResourceProvider()));
        container.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

        // Subtitle: "[Статус • ]Подтверждено через NothingGram"
        TextView subtitleView = new TextView(context);
        String statusTitle = (userId > 0) ? dm.getStatusBadgeTitleForUser(userId) : (isSelf ? dm.getStatusBadgeTitleForUser(myUserId) : null);
        if (!TextUtils.isEmpty(statusTitle)) {
            subtitleView.setText(statusTitle + " • " + getString(R.string.NothingDeviceSheetSubtitle));
        } else {
            subtitleView.setText(getString(R.string.NothingDeviceSheetSubtitle));
        }
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        subtitleView.setGravity(Gravity.CENTER);
        subtitleView.setTextColor(Theme.getColor(Theme.key_dialogTextGray2, fragment.getResourceProvider()));
        container.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

        // Big Phone Render
        int previewRes = NothingDeviceManager.getPreviewDrawableResId(modelKey);
        if (previewRes != 0) {
            ImageView phoneImage = new ImageView(context);
            phoneImage.setImageResource(previewRes);
            phoneImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
            container.addView(phoneImage, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 220, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 20));
        }

        // Close button
        BottomSheet[] sheetHolder = new BottomSheet[1];
        ButtonWithCounterView closeButton = new ButtonWithCounterView(context, fragment.getResourceProvider());
        closeButton.setText(getString(R.string.NothingDeviceSheetClose), false);
        closeButton.setOnClickListener(v -> {
            if (sheetHolder[0] != null) {
                sheetHolder[0].dismiss();
            }
        });
        container.addView(closeButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 4, 0, 0));

        builder.setCustomView(container);
        sheetHolder[0] = builder.create();
        sheetHolder[0].show();
    }
}
