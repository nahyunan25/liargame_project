package com.liargame.config;

import java.util.List;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor;

// 로비·대기실용 STOMP: 방 목록, 방 상태, 대기실 채팅 (ws://서버주소:8080/ws-stomp)
// [1201] WebSocketConfig에 있던 내용을 그대로 옮겨서 분리
// (한 클래스에 두면 GameController → RoomService → SimpMessagingTemplate → 이 설정 → GameController로
//  서로를 기다리는 순환 참조가 생겨 서버가 시작되지 않을 수 있음)
@Configuration
@EnableWebSocketMessageBroker
public class StompConfig implements WebSocketMessageBrokerConfigurer {

	@Override
	public void registerStompEndpoints(StompEndpointRegistry registry) {
		registry.addEndpoint("/ws-stomp")
				.addInterceptors(new HttpSessionHandshakeInterceptor(List.of("player")))
				.setAllowedOriginPatterns(                                  // ← 추가
		                    "https://liargameproject-production.up.railway.app", // 배포 주소
		                    "http://localhost:8080");                           // 로컬 개발
	}

	@Override
	public void configureMessageBroker(MessageBrokerRegistry registry) {
		registry.enableSimpleBroker("/topic");
		registry.setApplicationDestinationPrefixes("/app");
	}
}
