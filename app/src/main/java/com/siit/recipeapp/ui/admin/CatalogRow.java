package com.siit.recipeapp.ui.admin;

final class CatalogRow {
    final int type;
    final String id;
    final String name;
    final String description;

    CatalogRow(int type, String id, String name, String description) {

        this.type = type;
        this.id = id;
        this.name = name;
        this.description = description == null ? "" : description.trim();
    }
}
