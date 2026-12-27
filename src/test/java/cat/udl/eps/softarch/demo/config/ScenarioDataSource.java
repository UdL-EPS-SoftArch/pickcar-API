package cat.udl.eps.softarch.demo.config;

import org.h2.jdbcx.JdbcDataSource;
import org.springframework.jdbc.datasource.AbstractDataSource;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Data source that gives every scenario its own H2 in-memory database. Spring starts against a
 * template database, where Hibernate creates the schema and DBInitialization the initial data;
 * each scenario then works on a new copy of it, so it always begins from the same state (ids
 * included) and there is nothing to clean up nor any need to restart Spring.
 */
public class ScenarioDataSource extends AbstractDataSource {

    private final JdbcDataSource template = newDatabase();
    private List<String> templateScript;

    private static JdbcDataSource newDatabase() {
        JdbcDataSource database = new JdbcDataSource();
        database.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE");
        database.setUser("sa");
        database.setPassword("");
        return database;
    }

    /** Starts a scenario in the current thread, on a new copy of the template database. */
    public void beginScenario() throws SQLException {
        List<String> script = templateScript();
        JdbcDataSource database = newDatabase();
        try (Connection connection = database.getConnection(); Statement statement = connection.createStatement()) {
            // One by one: H2 parses again the rest of a script after each of its statements
            for (String sql : script) {
                statement.execute(sql);
            }
        }
        ScenarioContext.begin(database);
    }

    private synchronized List<String> templateScript() throws SQLException {
        if (templateScript == null) {
            List<String> script = new ArrayList<>();
            try (Connection connection = template.getConnection(); Statement statement = connection.createStatement();
                 ResultSet lines = statement.executeQuery("SCRIPT")) {
                while (lines.next()) {
                    script.add(lines.getString(1));
                }
            }
            templateScript = script;
        }
        return templateScript;
    }

    private JdbcDataSource currentDatabase() {
        ScenarioContext scenario = ScenarioContext.current();
        return scenario != null ? scenario.database() : template;
    }

    @Override
    public Connection getConnection() throws SQLException {
        return currentDatabase().getConnection();
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return currentDatabase().getConnection(username, password);
    }
}
