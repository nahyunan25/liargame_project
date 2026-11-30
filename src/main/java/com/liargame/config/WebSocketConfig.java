package com.liargame.config;



import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

//============== [1201] 로비와 대기실은 STOMP(/ws-stomp)로 방 목록, 방 상태, 채팅을 사용해서 추가했습니다 ==========
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor;
import java.util.List;
//===============================================================

import com.liargame.controller.GameController;



// 웹소켓 주소 등록: 브라우저는 ws://서버주소:8080/ws 로 접속
@Configuration
@EnableWebSocket
@EnableWebSocketMessageBroker //WebSocketMessageBrokerConfigurer 을 함께 상속받도록 수정
public class WebSocketConfig implements WebSocketConfigurer, WebSocketMessageBrokerConfigurer {

	private final GameController gameController;

	public WebSocketConfig(GameController gameController) {
		this.gameController = gameController;
	}

	@Override
	public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
		registry.addHandler(gameController, "/ws")
				.setAllowedOriginPatterns("*");   // 개발 중에는 모든 주소에서 접속 허용

	}
	
	//[1201] 추가
	@Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws-stomp")
                .addInterceptors(
                        new HttpSessionHandshakeInterceptor(List.of("player")));
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }
}