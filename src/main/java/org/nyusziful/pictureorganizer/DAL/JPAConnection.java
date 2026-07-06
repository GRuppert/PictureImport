package org.nyusziful.pictureorganizer.DAL;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.Persistence;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.LiquibaseException;
import liquibase.resource.ClassLoaderResourceAccessor;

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
     * to point at a throwaway database (e.g. a parallel scan that must not touch prod);
     * otherwise {@code pictureorganizer} (PROD), {@code devpictureorganizer} (DEV) or
     * {@code pictureorganizer_test} (TEST — a real MySQL schema the test suite drops and
     * rebuilds from the Liquibase changelog).
     *
     * <p>The override is restricted to {@code [A-Za-z0-9_]} because the name is
     * concatenated into the {@code CREATE DATABASE} statement. Destructive test helpers
     * (drop/truncate) additionally require the name to end with {@code _test} — an
     * overridden schema is safe from the test bootstrap unless named as a test schema.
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
        return switch (mode) {
            case DEV -> "devpictureorganizer";
            case TEST -> "pictureorganizer_test";
            case PROD -> "pictureorganizer";
        };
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
        // Both TEST and PROD/DEV use the mysql-picture unit (hbm2ddl=validate). In TEST we
        // first ensure the throwaway schema exists (built by Liquibase) and empty it, so each
        // freshly-built factory starts clean — the create-drop semantics the tests rely on.
        if (mode == DBMode.TEST) {
            truncateTestTables();
        }
        Map<String, String> properties = new HashMap<>();
        properties.put("jakarta.persistence.jdbc.url", mysqlUrl());
        factory = Persistence.createEntityManagerFactory("mysql-picture", properties);
    }

    /** Liquibase changelog (classpath) — the single source of truth for the schema. */
    private static final String CHANGELOG = "db/changelog/db.changelog-master.xml";

    /** Application tables, child-before-parent for clean truncation. */
    private static final String[] APP_TABLES = {
            "media_file_instance", "media_image", "media_file_version",
            "media_file", "image", "folder", "media_directory", "drive"
    };

    /**
     * One-command setup for a fresh PC: creates the MySQL database with the case-sensitive
     * collation if absent, then creates/upgrades the schema by running the Liquibase
     * changelog. Idempotent — safe to re-run (already-applied changesets are skipped).
     *
     * <p>Liquibase is the single source of truth for the schema; Hibernate is never allowed
     * to emit DDL (the {@link #getInstance()} factory stays on {@code validate}, which checks
     * the entity model against the Liquibase schema). In TEST mode this prepares the
     * throwaway test schema instead of prod.
     */
    public static void bootstrapSchema() {
        if (mode == DBMode.TEST) {
            ensureTestSchemaReady();
            return;
        }
        ensureDatabaseExists();
        runLiquibaseUpdate();
    }

    /** Runs the Liquibase changelog against the current schema (create + upgrade). */
    private static void runLiquibaseUpdate() {
        try (Connection c = DriverManager.getConnection(mysqlUrl(), MYSQL_USER, MYSQL_PASSWORD)) {
            Database database = DatabaseFactory.getInstance()
                    .findCorrectDatabaseImplementation(new JdbcConnection(c));
            try (Liquibase liquibase =
                         new Liquibase(CHANGELOG, new ClassLoaderResourceAccessor(), database)) {
                liquibase.update(new Contexts(), new LabelExpression());
            }
        } catch (SQLException | LiquibaseException e) {
            throw new RuntimeException("Liquibase schema update failed for " + schemaName(), e);
        }
    }

    // ── TEST-schema lifecycle (real MySQL, schema from Liquibase) ─────────────────────

    private static boolean testSchemaPrepared = false;

    /**
     * First TEST use per JVM: drop any stale test schema and rebuild it from the Liquibase
     * changelog, so it always matches the current changelog (no checksum drift from a
     * lingering schema). Idempotent afterwards.
     */
    private static void ensureTestSchemaReady() {
        if (testSchemaPrepared) return;
        assertTestSchema();
        dropTestDatabase();
        ensureDatabaseExists();
        runLiquibaseUpdate();
        testSchemaPrepared = true;
    }

    /**
     * Empties every application table in the test schema (FK checks off — the
     * media_file ⇄ media_file_version FKs are circular). Ensures the schema exists first.
     * Mirrors H2 create-drop's "fresh schema per factory" so tests start from empty.
     */
    public static void truncateTestTables() {
        ensureTestSchemaReady();
        try (Connection c = DriverManager.getConnection(mysqlUrl(), MYSQL_USER, MYSQL_PASSWORD);
             Statement s = c.createStatement()) {
            s.execute("SET FOREIGN_KEY_CHECKS = 0");
            for (String t : APP_TABLES) s.executeUpdate("TRUNCATE TABLE `" + t + "`");
            s.execute("SET FOREIGN_KEY_CHECKS = 1");
        } catch (SQLException e) {
            throw new RuntimeException("Could not truncate test schema " + schemaName(), e);
        }
    }

    /** Drops the test database (DROP DATABASE IF EXISTS). Guarded to TEST schemas only. */
    private static void dropTestDatabase() {
        assertTestSchema();
        String serverUrl = MYSQL_SERVER + MYSQL_PARAMS;
        try (Connection c = DriverManager.getConnection(serverUrl, MYSQL_USER, MYSQL_PASSWORD);
             Statement s = c.createStatement()) {
            s.executeUpdate("DROP DATABASE IF EXISTS `" + schemaName() + "`");
        } catch (SQLException e) {
            throw new RuntimeException("Could not drop test database " + schemaName(), e);
        }
    }

    /** Safety net: destructive helpers (drop/truncate) must only ever touch a TEST schema.
     *  Allowlist, not blocklist: anything not ending in "_test" is refused. Surefire
     *  inherits -D flags, so {@code mvn test -Dporg.db.schema=<live schema>} would
     *  otherwise aim the test bootstrap's DROP DATABASE at that live schema. */
    private static void assertTestSchema() {
        if (mode != DBMode.TEST)
            throw new IllegalStateException("Destructive test-schema op requested outside TEST mode");
        String s = schemaName();
        if (!s.endsWith("_test"))
            throw new IllegalStateException(
                    "Refusing destructive op on schema '" + s + "': test schemas must end with _test");
    }

    /** {@code CREATE DATABASE IF NOT EXISTS} with the case-sensitive collation, via a
     *  raw server connection (Hibernate/Liquibase can create tables but not the database
     *  itself, and the collation must be set at database-creation time so tables inherit it). */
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
