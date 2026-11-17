package io.mockx;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "io.mockx", exclude = RedisRepositoriesAutoConfiguration.class)
@EnableAsync
@EnableScheduling
public class MockxApplication {

    public static void main(String[] args) {
        SpringApplication.run(MockxApplication.class, args);
    }
}
