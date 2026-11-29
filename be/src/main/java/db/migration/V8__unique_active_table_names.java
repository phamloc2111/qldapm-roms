package db.migration;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

public class V8__unique_active_table_names extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        // V1's unnamed UNIQUE constraint has different generated names on H2 and PostgreSQL.
        List<String> constraints = new ArrayList<>();
        try (Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("""
                        SELECT tc.constraint_name
                        FROM information_schema.table_constraints tc
                        JOIN information_schema.key_column_usage kcu
                          ON tc.constraint_catalog = kcu.constraint_catalog
                         AND tc.constraint_schema = kcu.constraint_schema
                         AND tc.constraint_name = kcu.constraint_name
                        WHERE LOWER(tc.table_name) = 'restaurant_tables'
                          AND tc.table_schema = CURRENT_SCHEMA()
                          AND tc.constraint_type = 'UNIQUE'
                        GROUP BY tc.constraint_name
                        HAVING COUNT(*) = 1 AND LOWER(MIN(kcu.column_name)) = 'name'
                        """)) {
            while (result.next()) {
                constraints.add(result.getString(1));
            }
        }
        try (Statement statement = connection.createStatement()) {
            for (String constraint : constraints) {
                statement.execute("ALTER TABLE restaurant_tables DROP CONSTRAINT \""
                        + constraint.replace("\"", "\"\"") + "\"");
            }
            if ("PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())) {
                statement.execute("""
                        CREATE UNIQUE INDEX uq_restaurant_tables_active_name
                        ON restaurant_tables (name) WHERE is_active = TRUE
                        """);
            } else {
                // H2 has no partial indexes; inactive names become NULL and can repeat.
                statement.execute("""
                        ALTER TABLE restaurant_tables ADD COLUMN active_name VARCHAR(30)
                        GENERATED ALWAYS AS (CASE WHEN is_active THEN name ELSE NULL END)
                        """);
                statement.execute("""
                        CREATE UNIQUE INDEX uq_restaurant_tables_active_name
                        ON restaurant_tables (active_name)
                        """);
            }
        }
    }
}
