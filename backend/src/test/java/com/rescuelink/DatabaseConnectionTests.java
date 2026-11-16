package com.rescuelink;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Setup check: proves Neon PostgreSQL accepts a write and returns it.
 * Uses a temporary table inside a transaction that is rolled back,
 * so nothing is left in the database.
 */
@SpringBootTest
@Transactional
class DatabaseConnectionTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void canWriteAndReadFromDatabase() {
        jdbcTemplate.execute("CREATE TEMP TABLE setup_check (id INT, note TEXT) ON COMMIT DROP");
        jdbcTemplate.update("INSERT INTO setup_check (id, note) VALUES (?, ?)", 1, "hello neon");

        String note = jdbcTemplate.queryForObject("SELECT note FROM setup_check WHERE id = 1", String.class);

        assertEquals("hello neon", note);
    }
}
