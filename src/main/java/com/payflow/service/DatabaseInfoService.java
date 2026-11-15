package com.payflow.service;

import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

/**
 * Phase 1 only: proves the connection pool can reach the database.
 * The controller calls this service instead of touching the DataSource itself,
 * so the controller -> service layering is respected from day one.
 */
@Service
public class DatabaseInfoService {

    private final DataSource dataSource;

    public DatabaseInfoService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** Returns e.g. "MySQL 9.2.0". */
    public String describeDatabase() {
        // Borrow a connection from the pool; try-with-resources hands it back.
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            return metaData.getDatabaseProductName() + " " + metaData.getDatabaseProductVersion();
        } catch (SQLException e) {
            throw new IllegalStateException("Could not reach the database", e);
        }
    }
}
