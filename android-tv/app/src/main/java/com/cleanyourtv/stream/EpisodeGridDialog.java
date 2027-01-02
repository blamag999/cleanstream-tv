package com.cleanyourtv.stream;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class EpisodeGridDialog {
    private static final Pattern NUMBER = Pattern.compile("(\\d+)");

    private EpisodeGridDialog() {}

    static int columnCount(int screenWidthDp) {
        return Math.max(6, Math.min(8, screenWidthDp / 120));
    }

    static int findEpisode(List<String> labels, String value) {
        if (labels == null || labels.isEmpty() || value == null) return 0;
        String trimmed = value.trim();
        if (trimmed.isEmpty()) return 0;
        int targetNum;
        try {
            targetNum = Integer.parseInt(trimmed);
        } catch (NumberFormatException ignored) {
            return 0;
        }
        for (int i = 0; i < labels.size(); i++) {
            String label = labels.get(i);
            if (label == null) continue;
            Matcher matcher = NUMBER.matcher(label);
            if (matcher.find()) {
                try {
                    if (Integer.parseInt(matcher.group(1)) == targetNum) return i;
                } catch (NumberFormatException ignored) {
                    // Ignore unreasonably large numbers inside episode titles.
                }
            }
        }
        return Math.max(0, Math.min(labels.size() - 1, targetNum - 1));
    }

    static Dialog show(Activity activity, List<String> labels, int selected, IntConsumer onSelect) {
        if (labels == null || labels.isEmpty()) return null;
        int initialIndex = Math.max(0, Math.min(selected, labels.size() - 1));
        ColorStateList pillText = activity.getColorStateList(R.color.pill_text);

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(activity, 18), dp(activity, 16), dp(activity, 18), dp(activity, 16));
        panel.setBackgroundResource(R.drawable.episode_glass_surface);
        panel.setClipToOutline(true);

        TextView heading = new TextView(activity);
        heading.setText(R.string.choose_episode);
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(22);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        heading.setPadding(dp(activity, 8), 0, dp(activity, 8), dp(activity, 12));
        panel.addView(heading);

        LinearLayout jumpRow = new LinearLayout(activity);
        jumpRow.setOrientation(LinearLayout.HORIZONTAL);
        jumpRow.setGravity(Gravity.CENTER_VERTICAL);

        EditText jumpInput = new EditText(activity);
        jumpInput.setId(View.generateViewId());
        jumpInput.setSingleLine(true);
        jumpInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        jumpInput.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        jumpInput.setHint(R.string.episode_jump_hint);
        jumpInput.setTextSize(16);
        jumpInput.setTextColor(pillText);
        jumpInput.setHintTextColor(pillText);
        jumpInput.setSelectAllOnFocus(true);
        jumpInput.setPadding(dp(activity, 14), 0, dp(activity, 14), 0);
        jumpInput.setBackgroundResource(R.drawable.episode_tile_bg);
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(0, dp(activity, 48), 1f);
        jumpRow.addView(jumpInput, inputParams);

        TextView jumpButton = new TextView(activity);
        jumpButton.setId(View.generateViewId());
        jumpButton.setText(R.string.episode_jump_action);
        jumpButton.setTextSize(15);
        jumpButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        jumpButton.setTextColor(pillText);
        jumpButton.setGravity(Gravity.CENTER);
        jumpButton.setFocusable(true);
        jumpButton.setFocusableInTouchMode(true);
        jumpButton.setClickable(true);
        jumpButton.setBackgroundResource(R.drawable.episode_tile_bg);
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(dp(activity, 112), dp(activity, 48));
        buttonParams.leftMargin = dp(activity, 8);
        jumpRow.addView(jumpButton, buttonParams);

        jumpInput.setNextFocusRightId(jumpButton.getId());
        jumpButton.setNextFocusLeftId(jumpInput.getId());
        panel.addView(jumpRow);

        int screenWidth = activity.getResources().getConfiguration().screenWidthDp;
        int screenHeight = activity.getResources().getConfiguration().screenHeightDp;
        int columns = columnCount(screenWidth);

        RecyclerView recycler = new RecyclerView(activity);
        recycler.setId(View.generateViewId());
        recycler.setVerticalScrollBarEnabled(true);
        recycler.setClipToPadding(false);
        recycler.setPadding(0, dp(activity, 4), 0, dp(activity, 4));
        int halfGap = dp(activity, 4);
        recycler.addItemDecoration(new RecyclerView.ItemDecoration() {
            @Override
            public void getItemOffsets(@NonNull Rect outRect, @NonNull View view,
                                       @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
                outRect.set(halfGap, halfGap, halfGap, halfGap);
            }
        });

        TvGridLayoutManager layoutManager = new TvGridLayoutManager(
                activity, columns, dp(activity, 12), dp(activity, 6)) {
            @Override
            public View onInterceptFocusSearch(@NonNull View focused, int direction) {
                View itemView = findContainingItemView(focused);
                int pos = itemView == null ? RecyclerView.NO_POSITION : getPosition(itemView);
                int count = getItemCount();
                int spans = Math.max(1, getSpanCount());
                if (pos != RecyclerView.NO_POSITION && count > 0) {
                    if (direction == View.FOCUS_LEFT && (pos % spans == 0)) {
                        return focused;
                    }
                    if (direction == View.FOCUS_DOWN && (pos / spans) == ((count - 1) / spans)) {
                        return focused;
                    }
                }
                return super.onInterceptFocusSearch(focused, direction);
            }
        };
        recycler.setLayoutManager(layoutManager);

        boolean[] picked = {false};
        recycler.setAdapter(new EpisodeAdapter(activity, labels, initialIndex, pillText, position -> {
            if (picked[0]) return;
            picked[0] = true;
            hideKeyboard(activity, jumpInput);
            dialog.dismiss();
            onSelect.accept(position);
        }));

        LinearLayout.LayoutParams gridParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        gridParams.topMargin = dp(activity, 12);
        panel.addView(recycler, gridParams);

        Runnable performJump = () -> {
            hideKeyboard(activity, jumpInput);
            String value = jumpInput.getText() == null ? "" : jumpInput.getText().toString().trim();
            if (value.isEmpty()) {
                focusFirstVisibleEpisode(recycler, layoutManager);
                return;
            }
            int target = findEpisode(labels, value);
            focusEpisodePosition(recycler, layoutManager, target, dp(activity, 24));
        };

        jumpButton.setOnClickListener(v -> performJump.run());
        jumpInput.setOnEditorActionListener((view, actionId, event) -> {
            boolean submit = actionId == EditorInfo.IME_ACTION_GO
                    || actionId == EditorInfo.IME_ACTION_DONE
                    || actionId == EditorInfo.IME_ACTION_SEARCH
                    || (actionId == EditorInfo.IME_NULL
                    && event != null && event.getAction() == KeyEvent.ACTION_DOWN
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER);
            if (!submit) return false;
            performJump.run();
            return true;
        });

        View.OnKeyListener downToGrid = (view, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                hideKeyboard(activity, jumpInput);
                return focusFirstVisibleEpisode(recycler, layoutManager);
            }
            return false;
        };
        jumpInput.setOnKeyListener(downToGrid);
        jumpButton.setOnKeyListener(downToGrid);

        dialog.setContentView(panel);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.35f);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                try {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    window.setBackgroundBlurRadius(dp(activity, 20));
                } catch (RuntimeException ignored) {
                    // Fall back to translucent glass surface when window blur is unavailable.
                }
            }
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }
        dialog.show();
        if (window != null) {
            window.setLayout(dp(activity, Math.min(screenWidth - 32, 1120)),
                    dp(activity, Math.min(screenHeight - 40, 760)));
        }
        focusEpisodePosition(recycler, layoutManager, initialIndex, dp(activity, 24));
        return dialog;
    }

    private static void focusEpisodePosition(RecyclerView recycler, GridLayoutManager layoutManager,
                                             int position, int topOffsetPx) {
        RecyclerView.Adapter<?> adapter = recycler.getAdapter();
        int count = adapter == null ? 0 : adapter.getItemCount();
        if (count <= 0) return;
        int target = Math.max(0, Math.min(position, count - 1));
        layoutManager.scrollToPositionWithOffset(target, topOffsetPx);
        recycler.post(() -> {
            RecyclerView.ViewHolder holder = recycler.findViewHolderForAdapterPosition(target);
            if (holder != null) {
                holder.itemView.requestFocus();
            } else {
                recycler.post(() -> {
                    RecyclerView.ViewHolder attached = recycler.findViewHolderForAdapterPosition(target);
                    if (attached != null) attached.itemView.requestFocus();
                });
            }
        });
    }

    private static boolean focusFirstVisibleEpisode(RecyclerView recycler, GridLayoutManager layoutManager) {
        RecyclerView.Adapter<?> adapter = recycler.getAdapter();
        int count = adapter == null ? 0 : adapter.getItemCount();
        if (count <= 0) return false;
        int pos = layoutManager.findFirstCompletelyVisibleItemPosition();
        if (pos == RecyclerView.NO_POSITION) pos = layoutManager.findFirstVisibleItemPosition();
        if (pos == RecyclerView.NO_POSITION) pos = 0;
        RecyclerView.ViewHolder holder = recycler.findViewHolderForAdapterPosition(pos);
        if (holder != null && holder.itemView.requestFocus()) return true;
        focusEpisodePosition(recycler, layoutManager, pos, 0);
        return true;
    }

    private static void hideKeyboard(Activity activity, View target) {
        InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && target != null) {
            imm.hideSoftInputFromWindow(target.getWindowToken(), 0);
        }
    }

    private static final class EpisodeAdapter extends RecyclerView.Adapter<EpisodeAdapter.Holder> {
        private final Activity activity;
        private final List<String> labels;
        private final int selected;
        private final ColorStateList pillText;
        private final IntConsumer onClick;

        EpisodeAdapter(Activity activity, List<String> labels, int selected,
                       ColorStateList pillText, IntConsumer onClick) {
            this.activity = activity;
            this.labels = labels;
            this.selected = selected;
            this.pillText = pillText;
            this.onClick = onClick;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            TextView tile = new TextView(activity);
            tile.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            tile.setMinHeight(dp(activity, 48));
            tile.setPadding(dp(activity, 6), dp(activity, 6), dp(activity, 6), dp(activity, 6));
            tile.setGravity(Gravity.CENTER);
            tile.setSingleLine(true);
            tile.setEllipsize(TextUtils.TruncateAt.END);
            tile.setTextSize(14);
            tile.setBackgroundResource(R.drawable.episode_tile_bg);
            tile.setTextColor(pillText);
            tile.setFocusable(true);
            tile.setFocusableInTouchMode(true);
            tile.setClickable(true);
            Holder holder = new Holder(tile);
            tile.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return;
                onClick.accept(pos);
            });
            return holder;
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            holder.tile.setText(labels.get(position));
            boolean isSelected = position == selected;
            holder.tile.setSelected(isSelected);
            holder.tile.setTypeface(Typeface.DEFAULT, isSelected ? Typeface.BOLD : Typeface.NORMAL);
        }

        @Override
        public int getItemCount() {
            return labels.size();
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final TextView tile;

            Holder(TextView tile) {
                super(tile);
                this.tile = tile;
            }
        }
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
