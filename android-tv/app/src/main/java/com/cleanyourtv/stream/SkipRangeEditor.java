package com.cleanyourtv.stream;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

final class SkipRangeEditor {
    private static final int FIELD_COUNT = 3;
    private static final int[] UNITS = {
            R.string.skip_time_hours, R.string.skip_time_minutes, R.string.skip_time_seconds
    };

    private SkipRangeEditor() {}

    static AlertDialog show(Activity activity, List<SkipRanges.Range> ranges, int index, long position,
                     Consumer<List<SkipRanges.Range>> onSave) {
        boolean editing = index >= 0;
        SkipRanges.Range range = editing ? ranges.get(index) : null;
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        EditText[] fields = new EditText[2 * FIELD_COUNT];
        addRow(activity, form, fields, 0, R.string.skip_range_from, editing ? range.fromMs : position);
        addRow(activity, form, fields, FIELD_COUNT, R.string.skip_range_to, editing ? range.toMs : -1L);

        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle(editing ? R.string.skip_range_edit : R.string.skip_range_add)
                .setView(TvMenu.insetInput(activity, form))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null);
        if (editing) {
            builder.setNeutralButton(R.string.skip_range_remove, (dialog, which) -> {
                List<SkipRanges.Range> remaining = new ArrayList<>(ranges);
                remaining.remove(index);
                onSave.accept(remaining);
            });
        }

        AlertDialog dialog = builder.create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
        View saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        saveButton.setNextFocusUpId(fields[fields.length - 1].getId());
        connectFields(fields, saveButton);
        saveButton.setOnClickListener(v -> {
            for (EditText field : fields) field.setError(null);
            long from = readRow(fields, 0);
            long to = readRow(fields, FIELD_COUNT);
            if (from < 0L || to < 0L || to <= from) {
                EditText invalid = fields[from < 0L ? 1 : FIELD_COUNT + 1];
                invalid.requestFocus();
                invalid.setError(activity.getString(from < 0L || to < 0L
                        ? R.string.skip_time_invalid : R.string.skip_end_invalid));
                return;
            }
            List<SkipRanges.Range> updated = new ArrayList<>(ranges);
            SkipRanges.Range replacement = new SkipRanges.Range(from, to);
            if (editing) updated.set(index, replacement);
            else updated.add(replacement);
            onSave.accept(updated);
            dialog.dismiss();
        });
        fields[editing ? 0 : FIELD_COUNT + 1].requestFocus();
        return dialog;
    }

    private static void addRow(Activity activity, LinearLayout form, EditText[] fields, int offset,
                               int title, long timeMs) {
        TextView heading = new TextView(activity);
        heading.setText(title);
        heading.setTextSize(16);
        heading.setPadding(0, dp(activity, 8), 0, 0);
        form.addView(heading);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        form.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        long total = Math.min(timeMs / 1000L, 359_999L);
        long[] values = {total / 3600L, (total / 60L) % 60L, total % 60L};
        for (int column = 0; column < FIELD_COUNT; column++) {
            LinearLayout unit = new LinearLayout(activity);
            unit.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            unit.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            cell.setMarginEnd(dp(activity, 8));
            row.addView(unit, cell);

            EditText field = new EditText(activity);
            field.setId(View.generateViewId());
            field.setSingleLine(true);
            field.setInputType(InputType.TYPE_CLASS_NUMBER);
            field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(2)});
            field.setSelectAllOnFocus(true);
            field.setTextSize(20);
            field.setGravity(android.view.Gravity.CENTER);
            field.setHint(R.string.skip_time_placeholder);
            field.setContentDescription(activity.getString(R.string.skip_time_field,
                    activity.getString(title), activity.getString(UNITS[column])));
            if (timeMs >= 0L) field.setText(String.format(Locale.US, "%02d", values[column]));
            unit.addView(field, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView label = new TextView(activity);
            label.setText(UNITS[column]);
            unit.addView(label);
            fields[offset + column] = field;
        }
    }

    private static long readRow(EditText[] fields, int offset) {
        return SkipRanges.parseClockFields(fields[offset].getText().toString(),
                fields[offset + 1].getText().toString(), fields[offset + 2].getText().toString());
    }

    private static void connectFields(EditText[] fields, View saveButton) {
        for (int i = 0; i < fields.length; i++) {
            int index = i;
            int column = i % FIELD_COUNT;
            EditText field = fields[i];
            View next = i + 1 < fields.length ? fields[i + 1] : saveButton;
            if (column > 0) field.setNextFocusLeftId(fields[i - 1].getId());
            if (column < FIELD_COUNT - 1) field.setNextFocusRightId(fields[i + 1].getId());
            if (i >= FIELD_COUNT) field.setNextFocusUpId(fields[i - FIELD_COUNT].getId());
            field.setNextFocusDownId(i < FIELD_COUNT ? fields[i + FIELD_COUNT].getId() : saveButton.getId());
            field.setOnKeyListener((view, key, event) -> {
                int target = -1;
                if (key == KeyEvent.KEYCODE_DPAD_LEFT && column > 0) target = index - 1;
                if (key == KeyEvent.KEYCODE_DPAD_RIGHT && column < FIELD_COUNT - 1) target = index + 1;
                if (key == KeyEvent.KEYCODE_DPAD_UP && index >= FIELD_COUNT) target = index - FIELD_COUNT;
                if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
                    target = index < FIELD_COUNT ? index + FIELD_COUNT : fields.length;
                }
                if (target < 0) return false;
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    (target == fields.length ? saveButton : fields[target]).requestFocus();
                }
                return true;
            });
            field.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                    if (count > 0 && text.length() == 2 && field.hasFocus()) next.requestFocus();
                }
                @Override public void afterTextChanged(Editable text) {}
            });
            field.setImeOptions(next == saveButton
                    ? android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                    : android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
            field.setOnEditorActionListener((v, action, event) -> {
                if (action != android.view.inputmethod.EditorInfo.IME_ACTION_NEXT
                        && action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
                next.requestFocus();
                return true;
            });
        }
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
