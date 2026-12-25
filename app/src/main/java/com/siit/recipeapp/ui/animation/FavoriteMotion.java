package com.siit.recipeapp.ui.animation;

import android.view.View;

// Zajednicki pristup animaciji srca iz adaptera i detalja recepta
public final class FavoriteMotion {

    private FavoriteMotion() {
    }

    public static void play(View heart, boolean adding) {
        if (heart instanceof FavoriteImageButton) {
            ((FavoriteImageButton) heart).playHeart(adding);
        }
    }

    public static void reset(View heart) {
        if (heart instanceof FavoriteImageButton) {
            ((FavoriteImageButton) heart).resetHeart();
        }
    }
}
