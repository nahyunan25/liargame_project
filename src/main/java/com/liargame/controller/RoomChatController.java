
package com.liargame.controller;

import java.util.Map;

import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Controller;

import com.liargame.dto.GameMessageDto;
import com.liargame.model.Player;
import com.liargame.service.RoomChatService;

@Controller
public class RoomChatController {

    private final RoomChatService roomChatService;

    public RoomChatController(RoomChatService roomChatService) {
        this.roomChatService = roomChatService;
    }

    @MessageMapping("/rooms/{roomId}/chat")
    public void sendMessage(
            @DestinationVariable("roomId") int roomId,
            @Payload GameMessageDto dto,
            SimpMessageHeaderAccessor accessor) {

        // 메시지 유형 확인
        if (!"CHAT".equals(dto.getType())) {
            return;
        }

        // 방 번호 확인
        if (dto.getRoomId() == null ||
                dto.getRoomId() != roomId) {
            return;
        }

        // WebSocket 세션 속성 가져오기
        Map<String, Object> attributes =
                accessor.getSessionAttributes();

        if (attributes == null) {
            return;
        }

        // 기존 HTTP 세션에서 전달된 Player 객체
        Player player = (Player) attributes.get("player");

        if (player == null) {
            return;
        }

        // 메시지 내용 추출
        String message = dto.getString("text");

        // 채팅 서비스 호출
        roomChatService.sendMessage(
                roomId,
                player,
                message
        );
    }
}
