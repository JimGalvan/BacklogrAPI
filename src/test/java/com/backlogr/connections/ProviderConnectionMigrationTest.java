package com.backlogr.connections;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProviderConnectionMigrationTest {

    @Test
    void upgradesLegacyIntegrationSchemaToProviderNeutralConnections() throws Exception {
        Path database = Files.createTempFile("backlogr-migration-", ".db");
        String jdbcUrl = "jdbc:sqlite:" + database.toAbsolutePath();
        try {
            Flyway.configure()
                    .dataSource(jdbcUrl, null, null)
                    .locations("classpath:db/migration")
                    .load()
                    .migrate();

            try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
                assertTrue(tableExists(connection, "connections"));
                assertTrue(tableExists(connection, "connection_targets"));
                assertTrue(tableExists(connection, "authorization_states"));
                assertFalse(tableExists(connection, "user_integrations"));
                assertTrue(columnExists(connection, "connections", "auth_method"));
                assertTrue(columnExists(connection, "connections", "lifecycle_status"));
                assertTrue(columnExists(connection, "connections", "provider_metadata"));
            }
        } finally {
            Files.deleteIfExists(database);
        }
    }

    private boolean tableExists(Connection connection, String table) throws Exception {
        try (ResultSet result = connection.getMetaData().getTables(null, null, table, new String[]{"TABLE"})) {
            return result.next();
        }
    }

    private boolean columnExists(Connection connection, String table, String column) throws Exception {
        try (ResultSet result = connection.getMetaData().getColumns(null, null, table, column)) {
            return result.next();
        }
    }
}
