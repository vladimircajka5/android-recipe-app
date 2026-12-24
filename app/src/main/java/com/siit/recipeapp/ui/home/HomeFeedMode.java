package com.siit.recipeapp.ui.home;

final class HomeFeedMode {

    static final int POPULAR = 0;
    static final int NEWEST = 1;
    static final int VIEWED = 2;
    static final int COOKED = 3;
    static final int CAN_MAKE = 4;

    static final int MODE_COUNT = 5;

    private HomeFeedMode() {
    }

    static boolean requiresAccount(int mode) {
        return mode == POPULAR
                || mode == VIEWED
                || mode == COOKED
                || mode == CAN_MAKE;
    }

    static boolean isHistoryMode(int mode) {
        return mode == VIEWED || mode == COOKED;
    }
}