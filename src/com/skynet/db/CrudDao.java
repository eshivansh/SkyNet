package com.skynet.db;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * The four CRUD operations (Create, Read, Update, Delete) every table class offers.
 * T is the Java object (Flight, Passenger), K is the type of its primary key.
 */
public interface CrudDao<T, K> {
    boolean insert(T item) throws SQLException;              // Create

    Optional<T> findById(K id) throws SQLException;          // Read one (empty if not found)

    List<T> findAll() throws SQLException;                   // Read all

    boolean update(T item) throws SQLException;              // Update

    boolean delete(K id) throws SQLException;                // Delete
}
