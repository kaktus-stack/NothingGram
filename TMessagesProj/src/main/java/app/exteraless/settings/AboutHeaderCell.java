package app.exteraless.settings;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import app.exteraless.icons.IconPacksConfig;
import app.exteraless.icons.IconShapeHelper;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.nothing.NothingLocale;
import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/**
 * About-шапка корневого экрана exteraless.
 * Порт HeaderSettingsCell из exteraGram 12.9.0: логотип 72dp,
 * название 20sp bold, версия 15sp bold с кодом сборки в скобках.
 *
 * Форма логотипа — маска лаунчера, а не жёсткий круг: на прошивке со сквирклом
 * или каплей иконка в настройках выглядит так же, как на рабочем столе
 *. Переключается долгим
 * нажатием по самому логотипу, отдельной строки нет и у exteraGram.
 */
public class AboutHeaderCell extends LinearLayout {

    /** Цвет подложки иконки приложения: AMOLED Black (#000000) */
    public static final int LOGO_BACKGROUND = 0xFF000000;

    /** Путь формы логотипа. Считается один раз, сбрасывается при смене режима. */
    private Path shapePath;
    private final ImageView logo;
    private final LinearLayout mascotDock;
    private final FrameLayout speechBubble;
    private ObjectAnimator bubbleFloatAnim;

    private Path shapePath() {
        if (shapePath == null) {
            shapePath = IconShapeHelper.getFinalIconShapePath(72, 72, 18);
        }
        return shapePath;
    }

    public AboutHeaderCell(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);

        logo = new ImageView(context) {
            @Override
            public void draw(Canvas canvas) {
                canvas.save();
                canvas.clipPath(shapePath());
                super.draw(canvas);
                canvas.restore();
            }
        };
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setBackgroundColor(LOGO_BACKGROUND);
        logo.setImageResource(R.drawable.nothing_icon_foreground);
        logo.setOnLongClickListener(v -> {
            IconPacksConfig.toggleSystemIconShape();
            IconShapeHelper.invalidate();
            shapePath = null;
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS,
                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            v.invalidate();
            return true;
        });
        addView(logo, LayoutHelper.createLinear(72, 72,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 40, 0, 0));

        TextView title = new TextView(context);
        title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        title.setTypeface(org.telegram.nothing.ui.NothingTheme.getNdotFont());
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        title.setText(LocaleController.getString(R.string.OpenExtera));
        addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 50, 16, 50, 0));

        TextView version = new TextView(context);
        version.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        version.setTypeface(AndroidUtilities.bold());
        version.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        version.setGravity(Gravity.CENTER);
        version.setLineSpacing(AndroidUtilities.dp(2), 1f);
        version.setText(buildVersionString());
        addView(version, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 60, 2, 60, 14));

        // Mascot ("Палитра Смерти") with speech bubble above/beside her -> opens AI feature guide chat
        mascotDock = new LinearLayout(context);
        mascotDock.setOrientation(LinearLayout.VERTICAL);
        mascotDock.setGravity(Gravity.CENTER_HORIZONTAL);
        mascotDock.setClipChildren(false);
        mascotDock.setClipToPadding(false);

        speechBubble = new FrameLayout(context);
        GradientDrawable bubbleBg = new GradientDrawable();
        bubbleBg.setColor(0xFF121215);
        bubbleBg.setCornerRadius(AndroidUtilities.dp(14));
        bubbleBg.setStroke(AndroidUtilities.dp(1), 0x88D71921);
        speechBubble.setBackground(bubbleBg);
        speechBubble.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(8), AndroidUtilities.dp(14), AndroidUtilities.dp(8));

        LinearLayout bubbleTextCol = new LinearLayout(context);
        bubbleTextCol.setOrientation(LinearLayout.VERTICAL);
        bubbleTextCol.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView bubbleTitle = new TextView(context);
        bubbleTitle.setText(NothingLocale.tr("TAP ON ME! 🍎", "ТЫКНИ НА МЕНЯ! 🍎"));
        bubbleTitle.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        bubbleTitle.setTypeface(NothingTheme.getNdotFont());
        bubbleTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        bubbleTitle.setGravity(Gravity.CENTER);
        bubbleTextCol.addView(bubbleTitle);

        TextView bubbleSub = new TextView(context);
        bubbleSub.setText(NothingLocale.tr("AI chat guide for all NothingGram features", "Чат с ИИ: расскажу про все фишки NothingGram"));
        bubbleSub.setTextColor(NothingTheme.COLOR_TEXT_MUTED);
        bubbleSub.setTypeface(NothingTheme.getNtypeFont());
        bubbleSub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f);
        bubbleSub.setGravity(Gravity.CENTER);
        bubbleTextCol.addView(bubbleSub, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 2, 0, 0));

        speechBubble.addView(bubbleTextCol, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        mascotDock.addView(speechBubble, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 16, 0, 16, 4));

        // Thought-bubble tail dots leading down to mascot
        View dot1 = new View(context);
        dot1.setBackground(Theme.createCircleDrawable(AndroidUtilities.dp(6), 0xFFD71921));
        mascotDock.addView(dot1, LayoutHelper.createLinear(6, 6, Gravity.CENTER_HORIZONTAL, 26, 0, 0, 3));

        View dot2 = new View(context);
        dot2.setBackground(Theme.createCircleDrawable(AndroidUtilities.dp(4), 0x99D71921));
        mascotDock.addView(dot2, LayoutHelper.createLinear(4, 4, Gravity.CENTER_HORIZONTAL, 14, 0, 0, 3));

        ImageView mascotView = new ImageView(context);
        mascotView.setImageResource(R.drawable.nothing_mascot_palitra);
        mascotView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mascotDock.addView(mascotView, LayoutHelper.createLinear(104, 134, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 6));

        addView(mascotDock, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 2, 16, 12));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (speechBubble != null && bubbleFloatAnim == null) {
            bubbleFloatAnim = ObjectAnimator.ofFloat(speechBubble, View.TRANSLATION_Y, 0f, -AndroidUtilities.dp(4));
            bubbleFloatAnim.setDuration(1500);
            bubbleFloatAnim.setRepeatMode(ValueAnimator.REVERSE);
            bubbleFloatAnim.setRepeatCount(ValueAnimator.INFINITE);
            bubbleFloatAnim.setInterpolator(new AccelerateDecelerateInterpolator());
            bubbleFloatAnim.start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (bubbleFloatAnim != null) {
            bubbleFloatAnim.cancel();
            bubbleFloatAnim = null;
        }
    }

    public void setOnLogoClickListener(OnClickListener listener) {
        logo.setOnClickListener(listener);
    }

    public void setOnMascotClickListener(OnClickListener listener) {
        if (mascotDock != null) {
            mascotDock.setOnClickListener(listener);
        }
        if (speechBubble != null) {
            speechBubble.setOnClickListener(listener);
        }
    }

    /** "12.9.2 (1258)" — версия плюс versionCode из PackageInfo, как в оригинале. */
    public static String buildVersionString() {
        StringBuilder sb = new StringBuilder(BuildVars.BUILD_VERSION_STRING);
        try {
            PackageInfo info = ApplicationLoader.applicationContext.getPackageManager()
                    .getPackageInfo(ApplicationLoader.applicationContext.getPackageName(), 0);
            if (info != null) {
                sb.append(" (").append(info.versionCode).append(")");
            }
        } catch (Exception ignore) {
        }
        if (!TextUtils.isEmpty(BuildVars.BUILD_COMMIT_ID)) {
            sb.append(" · ").append(BuildVars.BUILD_COMMIT_ID);
        }
        return sb.toString();
    }
}
