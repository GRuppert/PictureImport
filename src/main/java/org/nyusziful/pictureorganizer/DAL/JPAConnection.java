package org.nyusziful.pictureorganizer.DAL;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.Persistence;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

public class JPAConnection {
    private EntityManager entityManager;
    private EntityManagerFactory factory;
    private static JPAConnection instance;

    public enum DBMode {
        TEST, DEV, PROD
    }
    private static DBMode mode = DBMode.PROD;

    // ── MySQL connection config (mirrors the mysql-picture unit in persistence.xml) ──
    private static final String MYSQL_SERVER = "jdbc:mysql://127.0.0.1:3306/";
    private static final String MYSQL_PARAMS = "?useUnicode=yes&characterEncoding=UTF-8";
    /** Credentials mirror persistence.xml (mysql-picture); kept here only for the raw
     *  bootstrap connection that creates the database before tables exist. */
    private static final String MYSQL_USER = "picture";
    private static final String MYSQL_PASSWORD = "picture";
    /** Case-sensitive collation — hashes/filenames must compare exactly. */
    private static final String MYSQL_COLLATION = "utf8mb4 COLLATE utf8mb4_0900_as_cs";

    /**
     * Schema name for the current mode. Override with {@code -Dporg.db.schema=<name>}
     * to point at a throwaway database (e.g. a test run that must not touch prod);
     * otherwise {@code devpictureorganizer} in DEV, else {@code pictureorganizer}.
     *
     * <p>The override is restricted to {@code [A-Za-z0-9_]} because the name is
     * concatenated into the {@code CREATE DATABASE} statement.
     */
    public static String schemaName() {
        String override = System.getProperty("porg.db.schema");
        if (override != null && !override.isBlank()) {
            String name = override.trim();
            if (!name.matches("[A-Za-z0-9_]+"))
                throw new IllegalArgumentException(
                        "porg.db.schema must match [A-Za-z0-9_]+, got: " + override);
            return name;
        }
        return (isDev() ? "dev" : "") + "pictureorganizer";
    }

    private static String mysqlUrl() {
        return MYSQL_SERVER + schemaName() + MYSQL_PARAMS;
    }

    public static JPAConnection getInstance() {
        if (instance == null) {
            instance = new JPAConnection();
        }
        return instance;
    }

    private JPAConnection() {
        if (mode == DBMode.TEST) {
            // H2 in-memory DB — Hibernate generates schema from entity annotations (create-drop)
            factory = Persistence.createEntityManagerFactory("h2-picture");
        } else {
            Map<String, String> properties = new HashMap<>();
            properties.put("jakarta.persistence.jdbc.url", mysqlUrl());
            factory = Persistence.createEntityManagerFactory("mysql-picture", properties);
        }
    }

    /**
     * One-command setup for a fresh PC (PROD/DEV mode only — TEST/H2 self-creates):
     * creates the MySQL database with the case-sensitive collation if absent, then
     * builds/upgrades all tables from the current entity model (V4 columns included)
     * via a throwaway {@code hbm2ddl=update} factory. Idempotent — safe to re-run.
     *
     * <p>Run this once before the first scan; the normal {@link #getInstance()}
     * factory stays on {@code validate}.
     */
    public static void bootstrapSchema() {
        if (mode == DBMode.TEST) {
            return; // H2 generates its own schema (create-drop)
        }
        ensureDatabaseExists();
        Map<String, String> properties = new HashMap<>();
        properties.put("jakarta.persistence.jdbc.url", mysqlUrl());
        properties.put("hibernate.hbm2ddl.auto", "update");
        EntityManagerFactory bootstrap = Persistence.createEntityManagerFactory("mysql-picture", properties);
        // Schema export runs during factory init; opening + closing an EM forces it.
        bootstrap.createEntityManager().close();
        bootstrap.close();
    }

    /** {@code CREATE DATABASE IF NOT EXISTS} with the case-sensitive collation, via a
     *  raw server connection (Hibernate can create tables but not the database itself,
     *  and the collation must be set at database-creation time so tables inherit it). */
    private static void ensureDatabaseExists() {
        String serverUrl = MYSQL_SERVER + MYSQL_PARAMS;
        try (Connection c = DriverManager.getConnection(serverUrl, MYSQL_USER, MYSQL_PASSWORD);
             Statement s = c.createStatement()) {
            s.executeUpdate("CREATE DATABASE IF NOT EXISTS `" + schemaName()
                    + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs");
        } catch (SQLException e) {
            throw new RuntimeException("Could not create database " + schemaName()
                    + " (collation " + MYSQL_COLLATION + ")", e);
        }
    }

    /**
     * Destroys the singleton so that a subsequent {@link #getInstance()} call
     * creates a fresh instance — useful in tests that need to switch modes between runs.
     *
     * <p>Call {@link #shutdown()} first to close any open EntityManager/factory.
     */
    public static void resetInstance() {
        instance = null;
    }

    public static boolean isDev() {
        return DBMode.DEV.equals(getMode());
    }

    public static boolean isTest() {
        return DBMode.TEST.equals(getMode());
    }

    public static DBMode getMode() {
        return mode;
    }
    public static void setMode(DBMode mode) {
        JPAConnection.mode = mode;
    }

    public EntityManager getEntityManager() {
        if (entityManager == null || !entityManager.isOpen()) {
            entityManager = factory.createEntityManager();
        }
        EntityTransaction transaction = entityManager.getTransaction();
        if (transaction == null || !transaction.isActive())
            transaction.begin();
        return entityManager;
    }


    public void closeEntityManager() {
        if (entityManager != null)
            entityManager.close();
    }

    public static void shutdown() {
        if (instance != null) {
            if (instance.factory != null ) {
                instance.closeEntityManager();
                instance.factory.close();
            }
        }
    }

    /**
     * Might fail as calling it directly
     */
    public void rollback() {
        getEntityManager().getTransaction().rollback();
    }

    /**
     * Might fail as calling it directly
     */
    public void commit() {
        getEntityManager().getTransaction().commit();
    }

}
