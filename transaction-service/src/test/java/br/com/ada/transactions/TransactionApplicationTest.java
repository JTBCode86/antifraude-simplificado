package br.com.ada.transactions;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

class TransactionApplicationTest {
    @Test
    void mainStartsSpringApplication() {
        String[] args = {"--spring.main.web-application-type=none"};
        try (MockedStatic<SpringApplication> application = mockStatic(SpringApplication.class)) {
            application.when(() -> SpringApplication.run(TransactionApplication.class, args))
                    .thenReturn(mock(ConfigurableApplicationContext.class));

            TransactionApplication.main(args);

            application.verify(() -> SpringApplication.run(TransactionApplication.class, args));
        }
    }
}
