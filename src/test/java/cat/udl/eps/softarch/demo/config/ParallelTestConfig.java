package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.domain.User;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.task.TaskDecorator;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Beans that let the scenarios share one Spring context and run in parallel. */
@Configuration
@Profile("test")
public class ParallelTestConfig {

    /** Lowest BCrypt cost: the default one takes tens of ms per login, and scenarios log in all the time. */
    private static final int BCRYPT_TEST_STRENGTH = 4;

    @Bean
    public ScenarioDataSource dataSource() {
        // Before DBInitialization, which needs the data source, stores the initial passwords
        User.passwordEncoder = new BCryptPasswordEncoder(BCRYPT_TEST_STRENGTH);
        return new ScenarioDataSource();
    }

    /** Same low cost for the encoder of the logins, which also hashes the ones of unknown users. */
    @Bean
    public static BeanPostProcessor fastPasswordEncoder() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                return bean instanceof BCryptPasswordEncoder ? new BCryptPasswordEncoder(BCRYPT_TEST_STRENGTH) : bean;
            }
        };
    }

    /** Runs each {@code @Async} task in the scenario that started it. */
    @Bean
    public TaskDecorator scenarioTaskDecorator() {
        return task -> {
            ScenarioContext scenario = ScenarioContext.current();
            return scenario != null ? scenario.bind(task) : task;
        };
    }
}
