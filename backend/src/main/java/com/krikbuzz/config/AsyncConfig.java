package com.krikbuzz.config;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableAsync
public class AsyncConfig {

  @Bean("aiExecutor")
  Executor aiExecutor() {
    var executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(2);
    executor.setMaxPoolSize(2);
    executor.setQueueCapacity(2);
    executor.setThreadNamePrefix("krikbuzz-ai-");
    // A skipped trigger is safe because pending jobs stay in PostgreSQL.
    executor.setRejectedExecutionHandler(
      new ThreadPoolExecutor.DiscardPolicy()
    );
    executor.initialize();
    return executor;
  }
}
