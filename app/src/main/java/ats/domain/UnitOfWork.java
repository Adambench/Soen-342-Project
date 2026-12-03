package ats.domain;

/**
 * Separated Interface (Fowler) to the persistence layer, so the domain, catalogs and controllers do not depend on SQL.
 * A system operation registers the objects it created, changed or removed, then calls commit() once:
 * everything is written in one database transaction.
 */
public interface UnitOfWork {
    void registerNew(Object entity);

    void registerDirty(Object entity);

    void registerRemoved(Object entity);

    void commit();

    /** Identity Field: the next unused id for the prefix, e.g. nextId("P") gives "P3". */
    String nextId(String prefix);
}
