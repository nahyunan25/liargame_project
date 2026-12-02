package com.liargame.controller;

import java.util.Map;


import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.liargame.dto.GameMessageDto;
import com.liargame.messaging.GameMessenger;
import com.liargame.messaging.SessionRegistry;
import com.liargame.model.Player;
import com.liargame.repository.GameRepository;
import com.liargame.service.GameService;
import com.liargame.service.RoomService;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

// 게임 화면의 웹소켓(/ws) 요청을 받아서 GameService로 넘김
// 방 관련(로비·대기실)은 RoomController(REST) + STOMP(/ws-stomp)가 담당
@Component
public class GameController extends TextWebSocketHandler {

	private final SessionRegistry sessionRegistry;
	private final GameMessenger messenger;
	private final JsonMapper jsonMapper;
	private final GameService gameService;

	public GameController(SessionRegistry sessionRegistry, GameMessenger messenger, JsonMapper jsonMapper,
			GameService gameService) {
		this.sessionRegistry = sessionRegistry;
		this.messenger = messenger;
		this.jsonMapper = jsonMapper;
		this.gameService = gameService;
	}

	// 브라우저가 접속했을 때
	@Override
	public void afterConnectionEstablished(WebSocketSession session) {
		Player player = sessionRegistry.register(session);
		messenger.log("접속: Player" + player.getId());
		messenger.sendTo(player, "CONNECTED", null, Map.of("playerId", player.getId()));
	}

	// 메시지가 들어왔을 때
	@Override
	protected void handleTextMessage(WebSocketSession session, TextMessage message) {
		Player player = sessionRegistry.getPlayer(session);
		if (player == null) return;

		GameMessageDto msg;
		try {
			msg = jsonMapper.readValue(message.getPayload(), GameMessageDto.class);
		} catch (JacksonException e) {
			messenger.sendTo(player, "ERROR", null, Map.of("message", "메시지 형식이 올바르지 않습니다."));
			return;
		}
		if (msg.getType() == null) return;

		messenger.log("Player" + player.getId() + " → " + msg.getType() + " " + msg.getData());

		// 서비스에서 오류가 나도 연결이 끊기지 않게 잡아둠
		// (예외가 밖으로 나가면 스프링이 이 사람의 웹소켓 연결을 닫아버림)
		try {
			dispatch(player, msg);
		} catch (Exception e) {
			e.printStackTrace();
			messenger.sendTo(player, "ERROR", msg.getRoomId(), Map.of("message", "요청을 처리하지 못했습니다."));
		}
	}

	// type에 맞는 서비스로 넘기기
	private void dispatch(Player player, GameMessageDto msg) {
		switch (msg.getType()) {
			case "PING" -> messenger.sendTo(player, "PONG", null, Map.of());

			// 게임 화면에 들어옴 → 게임 메시지를 받을 방에 등록, 전원이 모이면 게임 시작
			case "JOIN_GAME" -> gameService.joinGame(player, msg.getRoomId());

			// 게임 진행 (C: GameService)
			case "CHAT" -> gameService.handleChat(msg.getRoomId(), player, msg.getString("text"));
			case "VOTE" -> gameService.handleVote(msg.getRoomId(), player, msg.getInt("targetId"));
			case "GUESS" -> gameService.handleLiarGuess(msg.getRoomId(), player, msg.getString("answer"));
			case "REMAIN" -> gameService.handleRemain(msg.getRoomId(), player);
			case "LEAVE" -> gameService.handleLeave(msg.getRoomId(), player);
			
			default -> messenger.sendTo(player, "ERROR", null, Map.of("message", "알 수 없는 요청: " + msg.getType()));
		}
	}

	// 브라우저가 나갔을 때 (창 닫기, 새로고침, 페이지 이동 포함)
	@Override
	public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
		Player player = sessionRegistry.remove(session);
		if (player != null) {
			messenger.log("연결 종료: Player" + player.getId());
		}
	}
}
