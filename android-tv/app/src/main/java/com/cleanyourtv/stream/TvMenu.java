package com.cleanyourtv.stream;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.function.IntConsumer;

final class TvMenu {
    private TvMenu() {}

    static void show(Activity activity, int title, CharSequence[] options, int selected,
                     IntConsumer onSelect) {
        if (options.length == 0) return;
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll = new ScrollView(activity);
        scroll.setBackgroundResource(R.drawable.menu_surface);
        scroll.setClipToOutline(true);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(activity, 16);
        panel.setPadding(padding, padding, padding, padding);
        scroll.addView(panel);

        TextView heading = new TextView(activity);
        heading.setText(title);
        heading.setTextSize(22);
        heading.setTextColor(Color.WHITE);
        heading.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        heading.setPadding(dp(activity, 12), 0, 0, dp(activity, 12));
        panel.addView(heading);

        View initial = null;
        int focusIndex = Math.max(0, selected);
        for (int i = 0; i < options.length; i++) {
            int index = i;
            TextView row = new TextView(activity, null, 0, R.style.TvMenuRow);
            row.setText(options[i]);
            row.setSelected(i == selected);
            row.setFocusableInTouchMode(true);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 42));
            params.topMargin = dp(activity, 3);
            panel.addView(row, params);
            row.setOnClickListener(v -> {
                dialog.dismiss();
                onSelect.accept(index);
            });
            if (i == focusIndex) initial = row;
        }
        dialog.setContentView(scroll);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setDimAmount(0.65f);
        dialog.show();
        int width = Math.min(400, activity.getResources().getConfiguration().screenWidthDp - 48);
        int height = options.length * 45 + 72;
        int maxHeight = activity.getResources().getConfiguration().screenHeightDp - 48;
        window.setLayout(dp(activity, width), dp(activity, Math.min(height, maxHeight)));
        if (initial != null) initial.requestFocus();
    }

    static View insetInput(Activity activity, EditText input) {
        FrameLayout frame = new FrameLayout(activity);
        int inset = dp(activity, 24);
        frame.setPadding(inset, dp(activity, 8), inset, 0);
        frame.addView(input, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return frame;
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
