package com.siit.recipeapp.ui.map;

import android.util.Pair;

import androidx.core.content.ContextCompat;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.location.Location;

import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

final class RecipeMapMarkers<T> {

    private static final double SINGLE_LOCATION_ZOOM = 10.0;
    private static final double MAX_AUTO_ZOOM = 14.0;
    private static final double MAX_LATITUDE = 85.05112878;

    private final MapView mapView;
    private final List<Marker> markers = new ArrayList<>();
    private final int mapPadding;

    RecipeMapMarkers(MapView mapView) {
        this.mapView = mapView;

        mapPadding = Math.round(
                48 * mapView.getResources()
                        .getDisplayMetrics().density
        );

        mapView.addOnFirstLayoutListener(
                (view, left, top, right, bottom) -> focusMarkers()
        );
    }

    void render(
            List<T> entries,
            Function<T, Location> locationProvider,
            Consumer<List<T>> onMarkerClick,
            boolean focusMap) {

        clear();

        Map<Pair<Double, Double>, List<T>> groups =
                new LinkedHashMap<>();

        for (T entry : entries) {
            Location location = locationProvider.apply(entry);

            if (!hasValidCoordinates(location)) {
                continue;
            }

            Pair<Double, Double> coordinates = Pair.create(
                    location.getLatitude(),
                    location.getLongitude()
            );

            groups.computeIfAbsent(
                    coordinates,
                    key -> new ArrayList<>()
            ).add(entry);
        }

        for (Map.Entry<Pair<Double, Double>, List<T>> group
                : groups.entrySet()) {

            Pair<Double, Double> coordinates = group.getKey();
            List<T> recipes = group.getValue();

            GeoPoint position = new GeoPoint(
                    coordinates.first,
                    coordinates.second
            );

            Marker marker = new Marker(mapView);

            marker.setPosition(position);

            marker.setAnchor(
                    Marker.ANCHOR_CENTER,
                    Marker.ANCHOR_BOTTOM
            );

            marker.setIcon(ContextCompat.getDrawable(
                    mapView.getContext(),
                    R.drawable.ic_map_recipe_marker
            ));

            marker.setOnMarkerClickListener((selected, map) -> {
                onMarkerClick.accept(recipes);
                return true;
            });

            markers.add(marker);
            mapView.getOverlays().add(marker);
        }

        if (focusMap && mapView.isLayoutOccurred()) {
            focusMarkers();
        }

        mapView.invalidate();
    }

    private boolean hasValidCoordinates(Location location) {
        if (location == null
                || location.getLatitude() == null
                || location.getLongitude() == null) {
            return false;
        }

        double latitude = location.getLatitude();
        double longitude = location.getLongitude();

        return Double.isFinite(latitude)
                && Double.isFinite(longitude)
                && Math.abs(latitude) <= MAX_LATITUDE
                && Math.abs(longitude) <= 180.0;
    }

    private void focusMarkers() {
        if (markers.isEmpty()) {
            return;
        }

        if (markers.size() == 1) {
            mapView.getController().setZoom(
                    SINGLE_LOCATION_ZOOM
            );

            mapView.getController().setCenter(
                    markers.get(0).getPosition()
            );

            return;
        }

        List<GeoPoint> points = new ArrayList<>();

        for (Marker marker : markers) {
            points.add(marker.getPosition());
        }

        BoundingBox bounds = BoundingBox.fromGeoPoints(points);

        mapView.zoomToBoundingBox(
                bounds,
                false,
                mapPadding,
                MAX_AUTO_ZOOM,
                null
        );
    }

    void clear() {
        mapView.getOverlays().removeAll(markers);
        markers.clear();
        mapView.invalidate();
    }
}