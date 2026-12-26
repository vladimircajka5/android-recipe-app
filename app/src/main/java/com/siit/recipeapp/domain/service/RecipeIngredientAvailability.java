package com.siit.recipeapp.domain.service;

import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.ingredient.MeasurementUnit;
import com.siit.recipeapp.data.model.ingredient.Product;
import com.siit.recipeapp.data.model.pantry.PantryItem;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

public final class RecipeIngredientAvailability {
    public enum Reason {
        ABSENT, INSUFFICIENT, UNKNOWN_QUANTITY, INCOMPATIBLE_UNIT
    }

    public static final class MissingIngredient {
        public final String name;
        public final Reason reason;

        private MissingIngredient(String name, Reason reason) {
            this.name = name;
            this.reason = reason;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof MissingIngredient)) {
                return false;
            }
            MissingIngredient ingredient = (MissingIngredient) other;
            return name.equals(ingredient.name) && reason == ingredient.reason;
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, reason);
        }
    }

    private final Set<String> manualIds;
    private final Map<String, Stock> pantry;

    private RecipeIngredientAvailability(Set<String> manualIds, Map<String, Stock> pantry) {
        this.manualIds = manualIds;
        this.pantry = pantry;
    }

    public static RecipeIngredientAvailability manual(Set<String> ingredientIds) {
        return new RecipeIngredientAvailability(Set.copyOf(ingredientIds), Map.of());
    }

    public static RecipeIngredientAvailability pantry(List<PantryItem> entries, Map<String, Product> products,
                                                      LocalDate today) {
        return pantry(entries, products, entry -> true, today);
    }

    public static RecipeIngredientAvailability pantry(List<PantryItem> entries, Map<String, Product> products,
                                                      Set<String> selectedIds, LocalDate today) {
        return pantry(entries, products, entry -> selectedIds.contains(entry.getId()), today);
    }

    private static RecipeIngredientAvailability pantry(List<PantryItem> entries, Map<String, Product> products,
                                                       Predicate<PantryItem> include, LocalDate today) {
        Map<String, Stock> pantry = new HashMap<>();
        for (PantryItem entry : entries) {
            if (include.test(entry) && !isExpired(entry, today)) {
                Stock stock = pantry.computeIfAbsent(entry.getIngredientId(), id -> new Stock());
                Product product = entry.getProductId() == null ? null : products.get(entry.getProductId());
                stock.add(entry, product);
            }
        }
        return new RecipeIngredientAvailability(null, pantry);
    }

    public static boolean isExpired(PantryItem item, LocalDate today) {
        return item.getExpirationDate() != null && item.getExpirationDate().isBefore(today);
    }

    /** Returns null when the recipe lacks enough data to evaluate this filter. */
    public List<MissingIngredient> findMissing(List<RecipeIngredient> ingredients) {
        if (ingredients.isEmpty()) {
            return null;
        }
        Map<String, Requirement> requirements = new LinkedHashMap<>();
        for (RecipeIngredient row : ingredients) {
            Ingredient ingredient = row.getIngredient();
            if (ingredient == null || ingredient.getId() == null || ingredient.getId().isBlank()) {
                return null;
            }
            Requirement requirement = requirements.computeIfAbsent(ingredient.getId(),
                    id -> new Requirement(ingredient.getName() == null || ingredient.getName().isBlank()
                            ? id : ingredient.getName()));
            if (manualIds == null && !requirement.add(row)) {
                return null;
            }
        }

        List<MissingIngredient> missing = new ArrayList<>();
        for (Map.Entry<String, Requirement> entry : requirements.entrySet()) {
            Requirement required = entry.getValue();
            Reason reason = missingReason(entry.getKey(), required);
            if (reason != null) {
                missing.add(new MissingIngredient(required.name, reason));
            }
        }
        return List.copyOf(missing);
    }

    public List<RecipeIngredient> quantitiesToBuy(List<RecipeIngredient> ingredients) {
        Map<String, Map<String, BigDecimal>> unusedStock = new HashMap<>();
        List<RecipeIngredient> missing = new ArrayList<>();
        for (RecipeIngredient row : ingredients) {
            String ingredientId = row.getIngredient().getId();
            Stock stock = pantry.get(ingredientId);
            Double quantity = row.getQuantity();
            MeasurementUnit unit = row.getUnit();

            if (stock == null) {
                missing.add(row);
                continue;
            }
            if (quantity == null) {
                // A recipe with no quantity only needs the ingredient to be present.
                continue;
            }
            if (unit == null || unit.getId() == null || unit.getId().isBlank()
                    || !Double.isFinite(quantity) || quantity <= 0) {
                missing.add(row);
                continue;
            }

            Map<String, BigDecimal> remaining = unusedStock.computeIfAbsent(
                    ingredientId, id -> new HashMap<>(stock.amounts));
            String unitId = unit.getId();
            String baseUnit = baseUnit(unitId);
            BigDecimal required = toBaseAmount(unitId, BigDecimal.valueOf(quantity));
            BigDecimal available = remaining.getOrDefault(baseUnit, BigDecimal.ZERO);
            BigDecimal used = available.min(required);
            remaining.put(baseUnit, available.subtract(used));

            BigDecimal deficit = required.subtract(used);
            if (deficit.signum() > 0) {
                double amount = (unitId.equals(baseUnit) ? deficit : deficit.movePointLeft(3)).doubleValue();
                missing.add(new RecipeIngredient(amount, row.getIngredient(), unit));
            }
        }
        return missing;
    }

    private Reason missingReason(String ingredientId, Requirement requirement) {
        if (manualIds != null) {
            return manualIds.contains(ingredientId) ? null : Reason.ABSENT;
        }
        Stock stock = pantry.get(ingredientId);
        if (stock == null) {
            return Reason.ABSENT;
        }
        Reason reason = null;
        for (Map.Entry<String, BigDecimal> required : requirement.amounts.entrySet()) {
            BigDecimal amount = stock.amounts.get(required.getKey());
            if (amount == null || amount.compareTo(required.getValue()) < 0) {
                if (stock.unknownQuantity) {
                    return Reason.UNKNOWN_QUANTITY;
                }
                if (amount == null) {
                    reason = Reason.INCOMPATIBLE_UNIT;
                } else if (reason == null) {
                    reason = Reason.INSUFFICIENT;
                }
            }
        }
        return reason;
    }

    private static final class Requirement {
        private final String name;
        private final Map<String, BigDecimal> amounts = new HashMap<>();

        private Requirement(String name) {
            this.name = name;
        }

        private boolean add(RecipeIngredient row) {
            Double quantity = row.getQuantity();
            if (quantity == null) {
                return true;
            }
            MeasurementUnit unit = row.getUnit();
            String unitId = unit == null ? null : unit.getId();
            if (!Double.isFinite(quantity) || quantity <= 0 || unitId == null || unitId.isBlank()) {
                return false;
            }
            addAmount(amounts, unitId, BigDecimal.valueOf(quantity));
            return true;
        }
    }

    private static final class Stock {
        private final Map<String, BigDecimal> amounts = new HashMap<>();
        private boolean unknownQuantity;

        private void add(PantryItem item, Product product) {
            Double quantity = item.getQuantity();
            if (quantity == null || (item.getProductId() != null
                    && (product == null || product.getPackageQuantity() == null))) {
                unknownQuantity = true;
                return;
            }
            BigDecimal amount = BigDecimal.valueOf(quantity);
            if (product != null) {
                amount = amount.multiply(BigDecimal.valueOf(product.getPackageQuantity()));
            }
            String unitId = product == null ? item.getUnitId() : product.getUnitId();
            addAmount(amounts, unitId, amount);
        }
    }

    private static void addAmount(Map<String, BigDecimal> amounts, String unitId, BigDecimal value) {
        amounts.merge(baseUnit(unitId), toBaseAmount(unitId, value), BigDecimal::add);
    }

    private static String baseUnit(String unitId) {
        switch (unitId) {
            case "kg": return "g";
            case "l": return "ml";
            default: return unitId;
        }
    }

    private static BigDecimal toBaseAmount(String unitId, BigDecimal amount) {
        return unitId.equals(baseUnit(unitId)) ? amount : amount.movePointRight(3);
    }
}
