package app.exteraless.plugins.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.nothing.ui.NothingTheme;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;

public class PluginsActivity extends BaseFragment {

    @Override
    public View createView(Context context) {
        actionBar.setTitle("( NOTHING ) PLUGINS");
        actionBar.setBackButtonImage(org.telegram.messenger.R.drawable.ic_ab_back);
        actionBar.setActionBarMenuOnItemClick(new org.telegram.ui.ActionBar.ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        FrameLayout container = new FrameLayout(context);
        container.setBackgroundColor(NothingTheme.COLOR_AMOLED_BLACK);

        TextView label = new TextView(context);
        label.setText("NOTHING PLUGIN ENGINE 🔴\n\nInstall .nplug packages directly from chats\nwith integrated AI code audit.");
        label.setTextColor(NothingTheme.COLOR_PURE_WHITE);
        label.setTypeface(NothingTheme.getNdotFont());
        label.setTextSize(16);
        label.setGravity(Gravity.CENTER);

        container.addView(label, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));
        fragmentView = container;
        return fragmentView;
    }
}
