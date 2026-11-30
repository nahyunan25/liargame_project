
package com.liargame.service;

import java.util.Map;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import com.liargame.dto.GameMessageDto;
import com.liargame.model.Player;
import com.liargame.model.Room;

@Service
public class RoomChatService {

    private final RoomService roomService;
    private final SimpMessagingTemplate messagingTemplate;

    public RoomChatService(
            RoomService roomService,
            SimpMessagingTemplate messagingTemplate) {

        this.roomService = roomService;
        this.messagingTemplate = messagingTemplate;
    }

    // 대기실 채팅 메시지 전송
    public void sendMessage(
            int roomId,
            Player player,
            String message) {

        Room room = roomService.getRoom(roomId);

        // 존재하지 않는 방
        if (room == null) {
            return;
        }

        // 해당 방의 참가자가 아닌 경우
        if (player == null ||
                !room.getPlayers().contains(player)) {
            return;
        }

        // 대기실 상태에서만 채팅 가능
        if (!room.isWaiting()) {
            return;
        }

        // 메시지 유효성 검사
        if (message == null || message.isBlank()) {
            return;
        }

        if (message.length() > 500) {
            return;
        }

        // 공통 메시지 DTO 생성
        GameMessageDto dto = GameMessageDto.of(
                "CHAT",
                roomId,
                Map.of(
                    "playerId", player.getId(),
                    "text", message.trim()
                )
        );

        // 해당 방의 구독자에게 메시지 전송
        messagingTemplate.convertAndSend(
                "/topic/rooms/" + roomId + "/chat",
                dto
        );

        System.out.println(
                "[Room " + roomId + "] "
                + "Player " + player.getId()
                + ": " + message.trim()
        );
    }
}
