package com.siit.recipeapp.ui.map;

import com.siit.recipeapp.data.model.map.RecipeMapCluster.Level;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.map.RecipeMapEntry;

import org.osmdroid.events.MapListener;
import org.osmdroid.events.ScrollEvent;
import org.osmdroid.events.ZoomEvent;
import org.osmdroid.views.MapView;
import org.osmdroid.util.BoundingBox;

import java.util.ArrayList;
import java.util.List;

final class RecipeMapZoom implements MapListener {

    private static final double REGION_ZOOM = 5.0;
    private static final double RECIPE_ZOOM = 8.0;

    private static final long UPDATE_DELAY_MS = 180L;

    private final MapView mapView;
    private final Runnable onZoomChanged;

    RecipeMapZoom(MapView mapView, Runnable onZoomChanged) {
        this.mapView = mapView;
        this.onZoomChanged = onZoomChanged;

        mapView.addMapListener(this);
        mapView.addOnFirstLayoutListener(
                (view, left, top, right, bottom) ->
                        scheduleUpdate()
        );
    }

    Level resolveLevel(Level minimumLevel) {

        double zoom = mapView.getZoomLevelDouble();

        if (minimumLevel == Level.RECIPE
                || zoom >= RECIPE_ZOOM) {
            return Level.RECIPE;
        }

        if (minimumLevel == Level.REGION
                || zoom >= REGION_ZOOM) {
            return Level.REGION;
        }

        return Level.COUNTRY;
    }

    double maxAutoZoom(Level level) {

        switch (level) {

            case COUNTRY:
                return REGION_ZOOM - 1.0;

            case REGION:
                return RECIPE_ZOOM - 1.0;

            case RECIPE:
            default:
                return 14.0;
        }
    }

    @Override
    public boolean onZoom(ZoomEvent event) {
        scheduleUpdate();
        return false;
    }

    @Override
    public boolean onScroll(ScrollEvent event) {
        scheduleUpdate();
        return false;
    }

    private void scheduleUpdate() {
        mapView.removeCallbacks(onZoomChanged);

        mapView.postDelayed(
                onZoomChanged,
                UPDATE_DELAY_MS
        );
    }

    List<RecipeMapEntry> recipesInView(
            List<RecipeMapEntry> entries,
            int source) {

        if (!mapView.isLayoutOccurred()) {
            return entries;
        }

        BoundingBox bounds = mapView.getBoundingBox();

        List<RecipeMapEntry> visible = new ArrayList<>();

        for (RecipeMapEntry entry : entries) {

            if (!entry.hasCoordinates(source)) {
                visible.add(entry);
                continue;
            }

            Location location = entry.getLocation(source);

            if (bounds.contains(
                    location.getLatitude(),
                    location.getLongitude())) {

                visible.add(entry);
            }
        }

        return visible;
    }

    void cancel() {
        mapView.removeCallbacks(onZoomChanged);
    }

    void detach() {
        cancel();
        mapView.removeMapListener(this);
    }
}