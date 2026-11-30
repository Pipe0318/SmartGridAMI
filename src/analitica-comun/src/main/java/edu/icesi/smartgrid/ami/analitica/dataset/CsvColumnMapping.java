package edu.icesi.smartgrid.ami.analitica.dataset;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Explicit semantic-role to source-header mapping; no source column names are inferred. */
public record CsvColumnMapping(Map<String, String> columnsByRole) {
    public CsvColumnMapping {
        Objects.requireNonNull(columnsByRole, "columnsByRole is required");
        LinkedHashMap<String, String> copy = new LinkedHashMap<>();
        columnsByRole.forEach((role, column) -> {
            if (role == null || role.isBlank() || column == null || column.isBlank()) {
                throw new IllegalArgumentException("mapping roles and source columns must be non-blank");
            }
            if (copy.putIfAbsent(role, column) != null) {
                throw new IllegalArgumentException("duplicate semantic role: " + role);
            }
        });
        columnsByRole = Map.copyOf(copy);
    }

    public String columnFor(String semanticRole) {
        String column = columnsByRole.get(Objects.requireNonNull(semanticRole, "semanticRole is required"));
        if (column == null) {
            throw new IllegalArgumentException("semantic role is not mapped: " + semanticRole);
        }
        return column;
    }

    public void requireRoles(Set<String> requiredRoles, List<String> actualHeaders) {
        Objects.requireNonNull(requiredRoles, "requiredRoles is required");
        Objects.requireNonNull(actualHeaders, "actualHeaders is required");
        columnsByRole.forEach((role, column) -> {
            if (!actualHeaders.contains(column)) {
                throw new IllegalArgumentException("mapped source header is missing for role " + role + ": " + column);
            }
        });
        for (String role : requiredRoles) {
            columnFor(role);
        }
    }
}
