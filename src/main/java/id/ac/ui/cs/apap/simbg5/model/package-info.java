/**
 * JPA entities (the "M" of MVC). IDs owned by other services are stored as plain {@code String}
 * columns, never as foreign keys. Schema changes go through Flyway scripts in {@code db/migration}.
 */
package id.ac.ui.cs.apap.simbg5.model;
