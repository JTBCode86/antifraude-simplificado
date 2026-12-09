package br.com.ada.analysis;

import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

class AnalysisApplicationTest {
    @Test
    void mainStartsSpringApplication() {
        String[] args = {"--spring.main.web-application-type=none"};
        try (MockedStatic<SpringApplication> application = org.mockito.Mockito.mockStatic(SpringApplication.class)) {
            application.when(() -> SpringApplication.run(AnalysisApplication.class, args))
                    .thenReturn(mock(ConfigurableApplicationContext.class));

            AnalysisApplication.main(args);

            application.verify(() -> SpringApplication.run(AnalysisApplication.class, args));
        }
    }
}
