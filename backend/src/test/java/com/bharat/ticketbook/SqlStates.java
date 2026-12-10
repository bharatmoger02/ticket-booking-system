package com.bharat.ticketbook;

import java.sql.SQLException;

public final class SqlStates {

    public static final String UNIQUE_VIOLATION    = "23505";
    public static final String CHECK_VIOLATION     = "23514";
    public static final String EXCLUSION_VIOLATION = "23P01";

    private SqlStates() {}

    /** Walks the cause chain to the JDBC SQLException and returns its SQLState. */
    public static String of(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql) {
                return sql.getSQLState();
            }
        }
        return null;
    }
}