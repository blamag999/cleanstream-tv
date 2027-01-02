package com.cleanyourtv.stream;

import android.content.Context;
import android.graphics.Rect;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

final class TvGridLayoutManager extends GridLayoutManager {
    private final int verticalMarginPx;
    private final int horizontalMarginPx;

    TvGridLayoutManager(Context context, int spanCount, int verticalMarginPx, int horizontalMarginPx) {
        super(context, spanCount);
        this.verticalMarginPx = Math.max(0, verticalMarginPx);
        this.horizontalMarginPx = Math.max(0, horizontalMarginPx);
    }

    @Override
    public boolean requestChildRectangleOnScreen(@NonNull RecyclerView parent, @NonNull View child,
                                                 @NonNull Rect rect, boolean immediate,
                                                 boolean focusedChildVisible) {
        int availHeight = Math.max(0, parent.getHeight() - parent.getPaddingTop() - parent.getPaddingBottom());
        int safeV = Math.min(verticalMarginPx, Math.max(0, (availHeight - rect.height()) / 2));
        Rect padded = new Rect(
                rect.left - horizontalMarginPx,
                rect.top - safeV,
                rect.right + horizontalMarginPx,
                rect.bottom + safeV);
        return super.requestChildRectangleOnScreen(parent, child, padded, immediate, focusedChildVisible);
    }

    @Override
    public View onInterceptFocusSearch(@NonNull View focused, int direction) {
        View itemView = findContainingItemView(focused);
        int pos = itemView == null ? RecyclerView.NO_POSITION : getPosition(itemView);
        if (pos == RecyclerView.NO_POSITION) return super.onInterceptFocusSearch(focused, direction);
        int count = getItemCount();
        int spans = Math.max(1, getSpanCount());
        if (count <= 0) return super.onInterceptFocusSearch(focused, direction);

        if (direction == View.FOCUS_RIGHT && ((pos % spans == spans - 1) || pos == count - 1)) {
            return focused;
        }

        // Move vertically by one complete grid row, preserving the current column.
        // Geometry-based focus search can otherwise jump diagonally when poster
        // heights or title lengths differ between adjacent rows.
        if (direction == View.FOCUS_UP && pos >= spans) {
            View target = findViewByPosition(pos - spans);
            if (target != null) return target;
        }
        if (direction == View.FOCUS_DOWN) {
            int row = pos / spans;
            int lastRow = (count - 1) / spans;
            if (row < lastRow) {
                int targetPosition = pos + spans;
                if (targetPosition >= count) targetPosition = count - 1;
                View target = findViewByPosition(targetPosition);
                if (target != null) return target;
            }
        }
        return super.onInterceptFocusSearch(focused, direction);
    }
}
