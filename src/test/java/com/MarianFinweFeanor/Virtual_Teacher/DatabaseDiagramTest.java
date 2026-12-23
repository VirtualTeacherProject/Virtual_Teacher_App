package com.MarianFinweFeanor.Virtual_Teacher;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SCRUM-26: docs/database.md must show the schema the migrations build. When this
 * fails after a new migration, change the diagrams in that file.
 */
class DatabaseDiagramTest {

    private static final Pattern RELATION =
            Pattern.compile("^ +(\\w+) (\\|\\||\\|o)--(o\\{|o\\|) (\\w+) : \"(\\w+)\"$");
    private static final Pattern TABLE = Pattern.compile("^ +(\\w+) \\{$");
    private static final Pattern COLUMN = Pattern.compile("^ {8}\\w+ (\\w+).*$");

    private static final Set<String> overview = new TreeSet<>();
    private static final Set<String> relations = new TreeSet<>();
    private static final Set<String> columns = new TreeSet<>();
    private static JdbcTemplate jdbc;

    @BeforeAll
    static void readDiagramsAndMigrate() throws IOException {
        String section = "";
        String table = null;
        for (String line : Files.readAllLines(Path.of("docs/database.md"))) {
            Matcher relation = RELATION.matcher(line);
            Matcher tableStart = TABLE.matcher(line);
            Matcher column = COLUMN.matcher(line);
            if (line.startsWith("## ")) {
                section = line;
            } else if (relation.matches()) {
                String optional = relation.group(2).equals("|o") ? " optional" : "";
                (section.equals("## Overview") ? overview : relations).add(
                        relation.group(4) + "." + relation.group(5) + " -> " + relation.group(1) + optional);
            } else if (tableStart.matches()) {
                table = tableStart.group(1);
            } else if (column.matches()) {
                columns.add(table + "." + column.group(1));
            }
        }

        var dataSource = new DriverManagerDataSource("jdbc:h2:mem:diagram;DB_CLOSE_DELAY=-1", "sa", "");
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void diagramsShouldShowEveryColumn() {
        assertThat(columns).containsExactlyInAnyOrderElementsOf(jdbc.queryForList(
                "select lower(table_name) || '.' || lower(column_name) from information_schema.columns "
                        + "where table_schema = 'PUBLIC' and table_name <> 'flyway_schema_history'", String.class));
    }

    @Test
    void diagramsShouldShowEveryForeignKey_inTheOverviewAndInTheDetails() {
        Set<String> foreignKeys = new TreeSet<>(jdbc.queryForList("""
                select lower(fk.table_name) || '.' || lower(fk.column_name) || ' -> ' || lower(pk.table_name)
                       || case c.is_nullable when 'YES' then ' optional' else '' end
                from information_schema.referential_constraints r
                join information_schema.key_column_usage fk on fk.constraint_name = r.constraint_name
                join information_schema.key_column_usage pk on pk.constraint_name = r.unique_constraint_name
                     and pk.ordinal_position = fk.position_in_unique_constraint
                join information_schema.columns c on c.table_schema = fk.table_schema
                     and c.table_name = fk.table_name and c.column_name = fk.column_name
                where fk.table_schema = 'PUBLIC'
                """, String.class));

        assertThat(foreignKeys).isNotEmpty();
        assertThat(overview).isEqualTo(foreignKeys);
        assertThat(relations).isEqualTo(foreignKeys);
    }
}
