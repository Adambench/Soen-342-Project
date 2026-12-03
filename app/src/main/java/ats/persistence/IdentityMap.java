package ats.persistence;

import java.util.HashMap;
import java.util.Map;

/** Identity Map (Fowler): each row is loaded into exactly one object, which foreign keys are resolved to. */
class IdentityMap {
    private final Map<Class<?>, Map<String, Object>> objects = new HashMap<>();

    void put(Object entity, String id) {
        objects.computeIfAbsent(entity.getClass(), c -> new HashMap<>()).put(id, entity);
    }

    /** Null when no object of that class has the id. */
    <T> T find(Class<T> type, String id) {
        return type.cast(objects.getOrDefault(type, Map.of()).get(id));
    }

    /** Null when the id is null (an optional association). */
    <T> T get(Class<T> type, String id) {
        if (id == null) {
            return null;
        }
        Object entity = objects.getOrDefault(type, Map.of()).get(id);
        if (entity == null) {
            throw new PersistenceException("the database refers to a missing " + type.getSimpleName() + " " + id, null);
        }
        return type.cast(entity);
    }
}
