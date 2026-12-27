package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.config.RecordingMailSender.SentEmail;
import org.h2.jdbcx.JdbcDataSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Phaser;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * What a running scenario does not share with the others: its own in-memory database, the emails
 * it sent and its unfinished asynchronous tasks. All the scenarios use the same Spring context,
 * so this is what lets them run in parallel without seeing each other's data.
 * <p>
 * The scenario is bound to its thread. Threads started by a step inherit it, and
 * {@link ParallelTestConfig} hands it over to the {@code @Async} tasks.
 */
public final class ScenarioContext {

    private static final long ASYNC_TIMEOUT_SECONDS = 10;
    private static final ThreadLocal<ScenarioContext> CURRENT = new InheritableThreadLocal<>();

    private final JdbcDataSource database;
    private final List<SentEmail> sentEmails = new CopyOnWriteArrayList<>();
    /** One party for the scenario itself plus one for each unfinished asynchronous task. */
    private final Phaser asyncTasks = new Phaser(1);

    private ScenarioContext(JdbcDataSource database) {
        this.database = database;
    }

    /** Scenario of the current thread, or null outside a scenario (e.g. while Spring starts). */
    static ScenarioContext current() {
        return CURRENT.get();
    }

    /** Starts a scenario in the current thread, with the given database. */
    static void begin(JdbcDataSource database) {
        CURRENT.set(new ScenarioContext(database));
    }

    /** Ends the scenario of the current thread and drops its database. */
    public static void end() throws SQLException {
        ScenarioContext scenario = CURRENT.get();
        if (scenario == null) {
            return;
        }
        try {
            scenario.awaitAsyncTasks();
        } finally {
            CURRENT.remove();
            try (Connection connection = scenario.database.getConnection();
                 Statement statement = connection.createStatement()) {
                statement.execute("SHUTDOWN");
            }
        }
    }

    JdbcDataSource database() {
        return database;
    }

    List<SentEmail> sentEmails() {
        return sentEmails;
    }

    /** Makes a task run as part of this scenario, whichever thread executes it. */
    Runnable bind(Runnable task) {
        asyncTasks.register();
        return () -> {
            ScenarioContext previous = CURRENT.get();
            CURRENT.set(this);
            try {
                task.run();
            } finally {
                if (previous == null) {
                    CURRENT.remove();
                } else {
                    CURRENT.set(previous);
                }
                asyncTasks.arriveAndDeregister();
            }
        };
    }

    /** Waits until the asynchronous tasks started so far by the scenario have finished. */
    void awaitAsyncTasks() {
        try {
            asyncTasks.awaitAdvanceInterruptibly(asyncTasks.arrive(), ASYNC_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (TimeoutException e) {
            throw new IllegalStateException("Asynchronous tasks of the scenario did not finish in time", e);
        }
    }
}
