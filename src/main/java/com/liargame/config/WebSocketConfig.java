package com.liargame.config;

import java.util.List;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor;

import com.liargame.controller.GameController;

// 게임 화면용 웹소켓: 브라우저는 ws://서버주소:8080/ws 로 접속
// (로비·대기실용 STOMP 설정은 StompConfig로 분리)
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

	private final GameController gameController;

	public WebSocketConfig(GameController gameController) {
		this.gameController = gameController;
	}

	@Override
	public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
		registry.addHandler(gameController, "/ws")
				// 로비에서 만든 HTTP 세션의 player를 /ws 연결에도 넘겨줌
				// → 방(REST·STOMP)과 게임(/ws)이 같은 Player 객체를 쓰게 됨
				.addInterceptors(new HttpSessionHandshakeInterceptor(List.of("player")))
				.setAllowedOriginPatterns("*");   // 개발 중에는 모든 주소에서 접속 허용
	}
}