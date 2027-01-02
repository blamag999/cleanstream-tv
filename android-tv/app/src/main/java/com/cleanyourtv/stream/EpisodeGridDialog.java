package com.cleanyourtv.stream;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.function.IntConsumer;

final class EpisodeGridDialog {
    private static final Pattern NUMBER = Pattern.compile("(\\d+)");

    private EpisodeGridDialog() {}

    static Dialog show(Activity activity, List<String> labels, int selected, IntConsumer onSelect) {
        if (labels == null || labels.isEmpty()) return null;
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(activity, 18), dp(activity, 16), dp(activity, 18), dp(activity, 16));
        panel.setBackgroundResource(R.drawable.menu_surface);

        TextView heading = new TextView(activity);
        heading.setText(R.string.choose_episode);
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(22);
        heading.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        heading.setPadding(dp(activity, 8), 0, dp(activity, 8), dp(activity, 12));
        panel.addView(heading);

        LinearLayout jumpRow = new LinearLayout(activity);
        jumpRow.setOrientation(LinearLayout.HORIZONTAL);
        jumpRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText jumpInput = new EditText(activity);
        jumpInput.setSingleLine(true);
        jumpInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        jumpInput.setHint(R.string.episode_jump_hint);
        jumpInput.setTextSize(16);
        jumpInput.setSelectAllOnFocus(true);
        jumpInput.setPadding(dp(activity, 12), 0, dp(activity, 12), 0);
        jumpInput.setBackgroundResource(R.drawable.menu_row);
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(0, dp(activity, 48), 1f);
        jumpRow.addView(jumpInput, inputParams);

        TextView jumpButton = new TextView(activity);
        jumpButton.setText(R.string.episode_jump_action);
        jumpButton.setTextSize(15);
        jumpButton.setTextColor(Color.WHITE);
        jumpButton.setGravity(Gravity.CENTER);
        jumpButton.setFocusable(true);
        jumpButton.setClickable(true);
        jumpButton.setBackgroundResource(R.drawable.menu_row);
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(dp(activity, 112), dp(activity, 48));
        buttonParams.leftMargin = dp(activity, 8);
        jumpRow.addView(jumpButton, buttonParams);
        panel.addView(jumpRow);

        GridView grid = new GridView(activity);
        int columns = Math.max(6, Math.min(8,
                activity.getResources().getConfiguration().screenWidthDp / 120));
        grid.setNumColumns(columns);
        grid.setHorizontalSpacing(dp(activity, 8));
        grid.setVerticalSpacing(dp(activity, 8));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setSelector(android.R.color.transparent);
        grid.setVerticalScrollBarEnabled(true);
        grid.setFocusable(true);
        grid.setAdapter(new EpisodeAdapter(activity, labels, selected));
        LinearLayout.LayoutParams gridParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        gridParams.topMargin = dp(activity, 12);
        panel.addView(grid, gridParams);

        jumpButton.setOnClickListener(v -> {
            String value = jumpInput.getText().toString().trim();
            if (value.isEmpty()) return;
            int target = findEpisode(labels, value);
            grid.setSelection(target);
            grid.post(() -> {
                View child = grid.getChildAt(target - grid.getFirstVisiblePosition());
                if (child != null) child.requestFocus();
            });
        });

        dialog.setContentView(panel);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setDimAmount(0.68f);
        dialog.show();
        int screenWidth = activity.getResources().getConfiguration().screenWidthDp;
        int screenHeight = activity.getResources().getConfiguration().screenHeightDp;
        window.setLayout(dp(activity, Math.min(screenWidth - 32, 1120)),
                dp(activity, Math.min(screenHeight - 40, 760)));
        grid.setOnItemClickListener((parent, view, position, id) -> {
            dialog.dismiss();
            onSelect.accept(position);
        });
        grid.setSelection(Math.max(0, Math.min(selected, labels.size() - 1)));
        grid.post(() -> {
            View child = grid.getChildAt(grid.getSelectedItemPosition() - grid.getFirstVisiblePosition());
            if (child != null) child.requestFocus();
        });
        return dialog;
    }

    private static int findEpisode(List<String> labels, String value) {
        for (int i = 0; i < labels.size(); i++) {
            Matcher matcher = NUMBER.matcher(labels.get(i));
            if (matcher.find() && value.equals(matcher.group(1))) return i;
        }
        try {
            int ordinal = Integer.parseInt(value);
            return Math.max(0, Math.min(labels.size() - 1, ordinal - 1));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static final class EpisodeAdapter extends BaseAdapter {
        private final Activity activity;
        private final List<String> labels;
        private final int selected;

        EpisodeAdapter(Activity activity, List<String> labels, int selected) {
            this.activity = activity;
            this.labels = labels;
            this.selected = selected;
        }

        @Override public int getCount() { return labels.size(); }
        @Override public Object getItem(int position) { return labels.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
            TextView tile = convertView instanceof TextView ? (TextView) convertView : new TextView(activity);
            tile.setText(labels.get(position));
            tile.setTextColor(Color.WHITE);
            tile.setTextSize(14);
            tile.setGravity(Gravity.CENTER);
            tile.setSingleLine(true);
            tile.setEllipsize(TextUtils.TruncateAt.END);
            tile.setMinHeight(dp(activity, 48));
            tile.setPadding(dp(activity, 4), dp(activity, 6), dp(activity, 4), dp(activity, 6));
            tile.setBackgroundResource(R.drawable.menu_row);
            tile.setFocusable(true);
            tile.setClickable(false);
            tile.setSelected(position == selected);
            return tile;
        }
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
