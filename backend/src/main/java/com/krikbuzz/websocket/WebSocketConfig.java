package com.krikbuzz.websocket;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.*;
import org.springframework.web.socket.config.annotation.*;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

  private final MatchSocket socket;
  private final String origin;

  public WebSocketConfig(
    MatchSocket socket,
    @Value("${FRONTEND_URL:http://localhost:3000}") String origin
  ) {
    this.socket = socket;
    this.origin = origin;
  }

  @Override
  public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
    registry.addHandler(socket, "/ws").setAllowedOrigins(origin.split(","));
  }

  @Bean
  RedisMessageListenerContainer listener(RedisConnectionFactory connection) {
    var container = new RedisMessageListenerContainer();
    container.setConnectionFactory(connection);
    container.addMessageListener(
      (message, pattern) -> socket.dispatch(),
      new ChannelTopic("krikbuzz:events")
    );
    return container;
  }
}
