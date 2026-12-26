package com.siit.recipeapp.ui.animation;

import android.view.View;

// S1 Omogucava pokretanje animacije srca iz adaptera i detalja recepta.
public final class FavoriteMotion {

    // Constructor
    private FavoriteMotion() {
    }


    // ===== Animacija srca =====

    public static void play(View heart, boolean adding) {
        if (heart instanceof FavoriteImageButton) {
            ((FavoriteImageButton) heart).playHeart(adding);
        }
    }

    // Vracanje ikonice u pocetno stanje
    public static void reset(View heart) {
        if (heart instanceof FavoriteImageButton) {
            ((FavoriteImageButton) heart).resetHeart();
        }
    }
}
