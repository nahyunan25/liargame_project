
package com.liargame.config;

import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;

import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;

import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;

import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;

import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor;

import com.liargame.model.Player;
import com.liargame.model.Room;
import com.liargame.service.RoomService;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig
        implements WebSocketMessageBrokerConfigurer {

    private final ObjectProvider<RoomService> roomServiceProvider;

    public WebSocketConfig(
            ObjectProvider<RoomService> roomServiceProvider) {

        this.roomServiceProvider = roomServiceProvider;
    }


    // ================= WebSocket 연결 주소 =================

    @Override
    public void registerStompEndpoints(
            StompEndpointRegistry registry) {

        registry.addEndpoint("/ws")
                .addInterceptors(
                    new HttpSessionHandshakeInterceptor()
                );
    }


    // ================= 메시지 전달 경로 =================

    @Override
    public void configureMessageBroker(
            MessageBrokerRegistry registry) {

        // 서버에서 클라이언트로 메시지 전송
        registry.enableSimpleBroker("/topic");

        // 클라이언트에서 서버로 메시지 전송
        registry.setApplicationDestinationPrefixes("/app");
    }


    // ================= 메시지 권한 검사 =================

    @Override
    public void configureClientInboundChannel(
            ChannelRegistration registration) {

        registration.interceptors(new ChannelInterceptor() {

            @Override
            public Message<?> preSend(
                    Message<?> message,
                    MessageChannel channel) {

                StompHeaderAccessor accessor =
                    MessageHeaderAccessor.getAccessor(
                        message,
                        StompHeaderAccessor.class
                    );

                if (accessor == null) {
                    return message;
                }

                String destination = accessor.getDestination();

                Map<String, Object> attributes =
                    accessor.getSessionAttributes();

                Player player =
                    attributes != null &&
                    attributes.get("player") instanceof Player
                        ? (Player) attributes.get("player")
                        : null;


                // ================= 구독 요청 검사 =================

                if (StompCommand.SUBSCRIBE.equals(
                        accessor.getCommand())) {

                    // Player 객체가 없는 경우
                    if (player == null) {

                        throw new IllegalArgumentException(
                            "플레이어 접속 정보가 없습니다."
                        );
                    }


                    // 1. 로비 구독
                    if ("/topic/lobby".equals(destination)) {

                        return message;
                    }


                    // 2. 대기실 채팅 및 이벤트 구독
                    if (destination == null ||
                        !destination.matches(
                            "/topic/rooms/\\d+/(chat|events)")) {

                        throw new IllegalArgumentException(
                            "허용되지 않은 구독 경로입니다."
                        );
                    }

                    int roomId = Integer.parseInt(
                        destination.split("/")[3]
                    );

                    RoomService roomService =
                        roomServiceProvider.getObject();

                    Room room = roomService.getRoom(roomId);


                    // 해당 방의 참가자만 구독 가능
                    if (room == null ||
                        !room.getPlayers().contains(player)) {

                        throw new IllegalArgumentException(
                            "구독 권한이 없습니다."
                        );
                    }
                }


                // ================= 전송 요청 검사 =================

                if (StompCommand.SEND.equals(
                        accessor.getCommand())) {

                    if (player == null) {

                        throw new IllegalArgumentException(
                            "플레이어 접속 정보가 없습니다."
                        );
                    }

                    // 클라이언트가 브로커로 직접 전송하는 것 방지
                    if (destination == null ||
                        !destination.startsWith("/app/")) {

                        throw new IllegalArgumentException(
                            "허용되지 않은 전송 경로입니다."
                        );
                    }
                }

                return message;
            }
        });
    }
}
