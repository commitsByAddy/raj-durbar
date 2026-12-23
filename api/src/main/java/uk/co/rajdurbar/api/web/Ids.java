package uk.co.rajdurbar.api.web;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Resource ids in the paths and bodies of the staff requests. */
public final class Ids {

    private Ids() {}

    /** The UUID, or empty if {@code id} is null or not a UUID. */
    public static Optional<UUID> parse(String id) {
        try {
            return id == null ? Optional.empty() : Optional.of(UUID.fromString(id.strip()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /**
     * {@code ids} as UUIDs if they are each of {@code current} once, in some order.
     * Otherwise null (for example, another device added or deleted one).
     */
    public static List<UUID> newOrder(List<String> ids, List<UUID> current) {
        if (ids == null || ids.size() != current.size()) {
            return null;
        }
        List<UUID> out = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (String s : ids) {
            Optional<UUID> id = parse(s);
            if (id.isEmpty() || !seen.add(id.get())) {
                return null;
            }
            out.add(id.get());
        }
        return seen.equals(new HashSet<>(current)) ? out : null;
    }
}
