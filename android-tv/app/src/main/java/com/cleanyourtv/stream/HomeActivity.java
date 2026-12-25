package com.cleanyourtv.stream;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Lightweight entry point separating Live TV from the existing VOD experience. */
public final class HomeActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(48, 32, 48, 32);
        root.setBackgroundColor(0xFF101A2B);

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(30);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView subtitle = new TextView(this);
        subtitle.setText("Chọn khu vực giải trí");
        subtitle.setTextColor(0xFFDCEBFA);
        subtitle.setTextSize(17);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin = 12;
        subLp.bottomMargin = 34;
        root.addView(subtitle, subLp);

        root.addView(createChoice("TRUYỀN HÌNH TRỰC TIẾP", "Danh sách kênh, nhóm kênh và chuyển kênh", () ->
                startActivity(new Intent(this, LiveTvActivity.class))));
        root.addView(createChoice("PHIM VÀ VIDEO", "Kho phim và các nguồn VOD hiện tại", () ->
                startActivity(new Intent(this, MainActivity.class))));

        setContentView(root);
    }

    private View createChoice(String heading, String description, Runnable action) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setFocusable(true);
        card.setClickable(true);
        card.setPadding(28, 20, 28, 20);
        card.setBackgroundResource(android.R.drawable.dialog_holo_light_frame);
        TextView title = new TextView(this);
        title.setText(heading);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(21);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        TextView detail = new TextView(this);
        detail.setText(description);
        detail.setTextColor(0xFFDCEBFA);
        detail.setTextSize(14);
        LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(-1, -2);
        detailLp.topMargin = 6;
        card.addView(title);
        card.addView(detail, detailLp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(560, -2);
        lp.bottomMargin = 18;
        card.setOnClickListener(v -> action.run());
        card.setOnFocusChangeListener((v, focus) -> v.setAlpha(focus ? 1f : 0.82f));
        card.setOnKeyListener((v, key, event) -> {
            if (event.getAction() == android.view.KeyEvent.ACTION_UP
                    && (key == android.view.KeyEvent.KEYCODE_DPAD_CENTER || key == android.view.KeyEvent.KEYCODE_ENTER)) {
                action.run(); return true;
            }
            return false;
        });
        card.setAlpha(0.82f);
        return wrap(card, lp);
    }

    private View wrap(View child, LinearLayout.LayoutParams params) {
        LinearLayout holder = new LinearLayout(this);
        holder.setGravity(Gravity.CENTER);
        holder.addView(child, params);
        return holder;
    }
}
