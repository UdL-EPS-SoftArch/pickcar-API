package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.config.ScenarioContext;
import cat.udl.eps.softarch.demo.config.ScenarioDataSource;
import io.cucumber.java.After;
import io.cucumber.java.Before;

import java.sql.SQLException;

/** Gives each scenario its own database, before any other hook and until all of them have run. */
public class ScenarioIsolationHooks {

    private final ScenarioDataSource dataSource;

    public ScenarioIsolationHooks(ScenarioDataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Before(order = 0)
    public void beginScenario() throws SQLException {
        dataSource.beginScenario();
    }

    @After(order = 0)
    public void endScenario() throws SQLException {
        ScenarioContext.end();
    }
}
