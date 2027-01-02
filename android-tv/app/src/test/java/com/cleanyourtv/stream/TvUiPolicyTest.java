package com.cleanyourtv.stream;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class TvUiPolicyTest {

    @Test
    public void backOnSidebarAlwaysExitsSystem() {
        for (boolean search : new boolean[]{false, true}) {
            for (boolean hasInput : new boolean[]{false, true}) {
                assertEquals(
                        TvUiPolicy.BackAction.SYSTEM_EXIT,
                        TvUiPolicy.resolveBackAction(search, TvUiPolicy.FocusArea.SIDEBAR, hasInput));
            }
        }
    }

    @Test
    public void backInCategoryOrHistoryFocusesSidebarFromContent() {
        assertEquals(
                TvUiPolicy.BackAction.FOCUS_SIDEBAR,
                TvUiPolicy.resolveBackAction(false, TvUiPolicy.FocusArea.CONTENT_OR_CHROME, false));
        assertEquals(
                TvUiPolicy.BackAction.FOCUS_SIDEBAR,
                TvUiPolicy.resolveBackAction(false, TvUiPolicy.FocusArea.CONTENT_OR_CHROME, true));
    }

    @Test
    public void backInSearchContentFocusesSearchField() {
        assertEquals(
                TvUiPolicy.BackAction.FOCUS_SEARCH_FIELD,
                TvUiPolicy.resolveBackAction(true, TvUiPolicy.FocusArea.CONTENT_OR_CHROME, false));
        assertEquals(
                TvUiPolicy.BackAction.FOCUS_SEARCH_FIELD,
                TvUiPolicy.resolveBackAction(true, TvUiPolicy.FocusArea.CONTENT_OR_CHROME, true));
    }

    @Test
    public void backInSearchFieldDependsOnWhetherInputIsNonEmpty() {
        assertEquals(
                TvUiPolicy.BackAction.EXIT_SEARCH_TO_PREVIOUS_CATEGORY,
                TvUiPolicy.resolveBackAction(true, TvUiPolicy.FocusArea.SEARCH_FIELD, false));
        assertEquals(
                TvUiPolicy.BackAction.CONFIRM_LEAVE_SEARCH,
                TvUiPolicy.resolveBackAction(true, TvUiPolicy.FocusArea.SEARCH_FIELD, true));
    }

    @Test
    public void resolvesContentStatesClearly() {
        assertEquals(
                TvUiPolicy.ContentState.CONTENT,
                TvUiPolicy.resolveContentState(5, false, false, false, false));
        assertEquals(
                TvUiPolicy.ContentState.CONTENT,
                TvUiPolicy.resolveContentState(3, true, true, true, true));
        assertEquals(
                TvUiPolicy.ContentState.SEARCH_IDLE,
                TvUiPolicy.resolveContentState(0, true, false, false, false));
        assertEquals(
                TvUiPolicy.ContentState.LOADING,
                TvUiPolicy.resolveContentState(0, false, false, true, false));
        assertEquals(
                TvUiPolicy.ContentState.LOADING,
                TvUiPolicy.resolveContentState(0, true, true, true, false));
        assertEquals(
                TvUiPolicy.ContentState.NETWORK_ERROR,
                TvUiPolicy.resolveContentState(0, false, false, false, true));
        assertEquals(
                TvUiPolicy.ContentState.NETWORK_ERROR,
                TvUiPolicy.resolveContentState(0, true, true, false, true));
        assertEquals(
                TvUiPolicy.ContentState.EMPTY,
                TvUiPolicy.resolveContentState(0, false, false, false, false));
        assertEquals(
                TvUiPolicy.ContentState.EMPTY,
                TvUiPolicy.resolveContentState(0, true, true, false, false));
    }

    @Test
    public void nextBoundedGridIndexClampsEdgesAndHandlesPartialLastRow() {
        // 3 columns, 7 items: [0,1,2], [3,4,5], [6]
        assertEquals(0, TvUiPolicy.nextBoundedGridIndex(0, 7, 3, TvUiPolicy.GridDirection.LEFT));
        assertEquals(3, TvUiPolicy.nextBoundedGridIndex(3, 7, 3, TvUiPolicy.GridDirection.LEFT));
        assertEquals(6, TvUiPolicy.nextBoundedGridIndex(6, 7, 3, TvUiPolicy.GridDirection.LEFT));
        assertEquals(1, TvUiPolicy.nextBoundedGridIndex(2, 7, 3, TvUiPolicy.GridDirection.LEFT));
        assertEquals(3, TvUiPolicy.nextBoundedGridIndex(4, 7, 3, TvUiPolicy.GridDirection.LEFT));

        assertEquals(2, TvUiPolicy.nextBoundedGridIndex(2, 7, 3, TvUiPolicy.GridDirection.RIGHT));
        assertEquals(5, TvUiPolicy.nextBoundedGridIndex(5, 7, 3, TvUiPolicy.GridDirection.RIGHT));
        assertEquals(6, TvUiPolicy.nextBoundedGridIndex(6, 7, 3, TvUiPolicy.GridDirection.RIGHT));
        assertEquals(1, TvUiPolicy.nextBoundedGridIndex(0, 7, 3, TvUiPolicy.GridDirection.RIGHT));
        assertEquals(4, TvUiPolicy.nextBoundedGridIndex(3, 7, 3, TvUiPolicy.GridDirection.RIGHT));

        assertEquals(0, TvUiPolicy.nextBoundedGridIndex(0, 7, 3, TvUiPolicy.GridDirection.UP));
        assertEquals(2, TvUiPolicy.nextBoundedGridIndex(2, 7, 3, TvUiPolicy.GridDirection.UP));
        assertEquals(1, TvUiPolicy.nextBoundedGridIndex(4, 7, 3, TvUiPolicy.GridDirection.UP));
        assertEquals(3, TvUiPolicy.nextBoundedGridIndex(6, 7, 3, TvUiPolicy.GridDirection.UP));

        assertEquals(6, TvUiPolicy.nextBoundedGridIndex(6, 7, 3, TvUiPolicy.GridDirection.DOWN));
        assertEquals(6, TvUiPolicy.nextBoundedGridIndex(4, 7, 3, TvUiPolicy.GridDirection.DOWN));
        assertEquals(6, TvUiPolicy.nextBoundedGridIndex(5, 7, 3, TvUiPolicy.GridDirection.DOWN));
        assertEquals(4, TvUiPolicy.nextBoundedGridIndex(1, 7, 3, TvUiPolicy.GridDirection.DOWN));

        assertEquals(-1, TvUiPolicy.nextBoundedGridIndex(0, 0, 3, TvUiPolicy.GridDirection.RIGHT));
    }
}
