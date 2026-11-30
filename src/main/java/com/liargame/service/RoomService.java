
package com.liargame.service;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.annotation.PostConstruct;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import com.liargame.dto.CreateRoomDto;
import com.liargame.dto.RoomDto;
import com.liargame.dto.GameMessageDto;

import com.liargame.model.Difficulty;
import com.liargame.model.GameMode;
import com.liargame.model.Player;
import com.liargame.model.Room;
import com.liargame.model.RoomState;

import com.liargame.repository.RoomRepository;

@Service
public class RoomService {

    private final Map<Integer, Room> rooms =
            new LinkedHashMap<>();

    private final RoomRepository roomRepository;

    private final SimpMessagingTemplate messagingTemplate;

    public RoomService(
            RoomRepository roomRepository,
            SimpMessagingTemplate messagingTemplate) {

        this.roomRepository = roomRepository;
        this.messagingTemplate = messagingTemplate;
    }


    // ================ 테스트용 DB 초기화 =================

    // 주의: 서버 재시작 시 모든 방 데이터 삭제
    @PostConstruct
    public synchronized void resetRooms() throws SQLException {

        roomRepository.resetRooms();

        rooms.clear();

        System.out.println("전체 방 초기화 완료");
    }


    // ================ 방 생성, 삭제, 검색 =================

    public synchronized Room createRoom(
            Player host, CreateRoomDto dto) throws SQLException {

        // 1. 요청 DTO에서 정보 가져오기
        String title = dto.getTitle();
        GameMode gameMode = dto.getGameMode();
        Difficulty difficulty = dto.getDifficulty();

        int maxPlayers = dto.getMaxPlayers();

        boolean isPublic = dto.isPublic();

        String password = isPublic ? null : dto.getPassword();


        // 2. DB에 저장할 DTO 생성
        RoomDto roomDto = new RoomDto();

        roomDto.setTitle(title);
        roomDto.setGameMode(gameMode);
        roomDto.setDifficulty(difficulty);
        roomDto.setMaxPlayers(maxPlayers);
        roomDto.setCurrentPlayers(1);
        roomDto.setPublic(isPublic);
        roomDto.setPassword(password);
        roomDto.setState(RoomState.WAITING);


        // 3. DB에 저장하고 방 ID 반환받기
        int roomId = roomRepository.insertRoom(roomDto);


        // 4. 실제 Room 객체 생성
        Room room = new Room(
            host, roomId, title, gameMode,
            difficulty, maxPlayers, isPublic, password
        );


        // 5. 서버 메모리에 방 등록
        rooms.put(roomId, room);
        sendLobbyUpdate();

        return room;
    }


    public synchronized void deleteRoom(
            int roomId) throws SQLException {

        roomRepository.deleteRoom(roomId);

        rooms.remove(roomId);
        sendLobbyUpdate();
    }


    // 제목으로 방 찾기
    public synchronized List<Room> searchRoom(String title) {

        List<Room> result = new ArrayList<>();

        for (Room room : rooms.values()) {

            if (room.getTitle().contains(title)) {

                result.add(room);
            }
        }

        return result;
    }


    // ================ 방 입장, 퇴장 =================

    public synchronized boolean joinRoom(
            int roomId, Player player, String password)
            throws SQLException {

        Room room = getRoom(roomId);

        if (room == null || player == null) {
            return false;
        }

        if (!room.isWaiting()) {
            return false;
        }

        if (!room.checkPassword(password)) {
            return false;
        }

        // 중복 입장 방지
        if (room.getPlayers().contains(player)) {
            return false;
        }

        if (!room.addPlayer(player)) {
            return false;
        }

        updatePlayerCount(room);


        // 참가자 입장 이벤트 전송
        sendRoomEvent(
            "PLAYER_JOIN",
            roomId,
            Map.of(
                "playerId", player.getId(),
                "currentPlayers", room.getPlayerCount()
            )
        );

        return true;
    }


    public synchronized void leaveRoom(
            int roomId, Player player) throws SQLException {

        Room room = getRoom(roomId);

        if (room == null || player == null) {
            return;
        }

        // 해당 방의 참가자인지 확인
        if (!room.getPlayers().contains(player)) {
            return;
        }

        // 퇴장 전에 기존 ID 및 방장 여부 저장
        int playerId = player.getId();

        boolean wasHost = player.equals(room.getHost());


        // 플레이어 제거
        room.removePlayer(player);


        // 빈 방 삭제
        if (room.isEmpty()) {

            deleteRoom(roomId);

            return;
        }


        // 기존 방장이 퇴장했다면 방장 변경
        if (wasHost) {

            room.changeHost();
        }

        updatePlayerCount(room);


        // 참가자 퇴장 이벤트
        sendRoomEvent(
            "PLAYER_LEAVE",
            roomId,
            Map.of(
                "playerId", playerId,
                "currentPlayers", room.getPlayerCount()
            )
        );


        // 방장 변경 이벤트
        if (wasHost) {

            sendRoomEvent(
                "HOST_CHANGE",
                roomId,
                Map.of(
                    "hostId", room.getHost().getId()
                )
            );
        }
    }


    // ================ 방 정보 조회 =================

    public synchronized Room getRoom(int roomId) {

        return rooms.get(roomId);
    }


    public List<RoomDto> getRoomList() throws SQLException {

        return roomRepository.getAllRooms();
    }


    public synchronized List<Room> getAllRooms() {

        return new ArrayList<>(rooms.values());
    }


    public int getPlayerNumber(int roomId, Player player) {

        Room room = getRoom(roomId);

        if (room == null) {
            return 0;
        }

        return room.getPlayerNumber(player);
    }


    // 대기실 상세 정보 조회
    public synchronized Map<String, Object> getRoomInfo(
            int roomId, Player player) {

        Room room = getRoom(roomId);

        if (room == null) {

            throw new IllegalArgumentException(
                "존재하지 않는 방입니다."
            );
        }

        if (!room.getPlayers().contains(player)) {

            throw new IllegalArgumentException(
                "입장하지 않은 방입니다."
            );
        }

        Map<String, Object> info = new LinkedHashMap<>();

        info.put("roomId", room.getRoomId());
        info.put("title", room.getTitle());
        info.put("gameMode", room.getGameMode());
        info.put("difficulty", room.getDifficulty());
        info.put("maxPlayers", room.getMaxPlayers());
        info.put("currentPlayers", room.getPlayerCount());
        info.put("state", room.getState());
        info.put("isPublic", room.isPublic());

        info.put("hostId", room.getHost().getId());
        info.put("myId", player.getId());
        info.put("isHost", player.equals(room.getHost()));
        info.put("canStart", canStartGame(room, player));

        List<Integer> playerIds = new ArrayList<>();

        for (Player p : room.getPlayers()) {

            playerIds.add(p.getId());
        }

        info.put("players", playerIds);

        return info;
    }


    // ================ 게임 시작 및 종료 =================

    private boolean canStartGame(Room room, Player player) {

        if (player == null || !player.equals(room.getHost())) {
            return false;
        }

        if (!room.isWaiting()) {
            return false;
        }

        if (room.getPlayerCount() < 3) {
            return false;
        }

        for (Player p : room.getPlayers()) {

            if (p.isChoosingRemain()) {

                return false;
            }
        }

        return true;
    }


    public synchronized boolean startGame(
            int roomId, Player player) throws SQLException {

        Room room = getRoom(roomId);

        if (room == null || !canStartGame(room, player)) {

            return false;
        }

        room.startGame();

        updateState(room);


        // 게임 시작 이벤트
        sendRoomEvent(
            "GAME_START",
            roomId,
            Map.of(
                "state", room.getState().name()
            )
        );

        return true;
    }


    public synchronized void returnToWaiting(
            int roomId) throws SQLException {

        Room room = getRoom(roomId);

        if (room == null) {
            return;
        }

        room.returnToWaiting();

        updateState(room);


        // 대기 상태 복귀 이벤트
        sendRoomEvent("GAME_END", roomId,
                Map.of("state", "WAITING"));
    }
    
 // 로비의 방 목록 갱신 알림
    private void sendLobbyUpdate() {

        GameMessageDto dto = GameMessageDto.of(
            "LOBBY_UPDATE",
            null,
            Map.of()
        );

        try {
            messagingTemplate.convertAndSend(
                "/topic/lobby",
                dto
            );
        } catch (RuntimeException e) {
            System.err.println(
                "로비 이벤트 전송 실패: " + e.getMessage()
            );
        }
    }


    // ================ DB 갱신 =================

    private void updatePlayerCount(Room room)
            throws SQLException {

        System.out.println(
            "방 ID: " + room.getRoomId()
        );

        System.out.println(
            "현재 인원: " + room.getPlayerCount()
        );

        roomRepository.updatePlayerCount(
            room.getRoomId(),
            room.getPlayerCount()
        );
        sendLobbyUpdate();
    }


    private void updateState(Room room)
            throws SQLException {

        roomRepository.updateState(
            room.getRoomId(),
            room.getState()
        );
        sendLobbyUpdate();
    }


    // ================ WebSocket 이벤트 전송 =================

    private void sendRoomEvent(
            String type,
            int roomId,
            Map<String, Object> data) {

        GameMessageDto dto = GameMessageDto.of(
            type,
            roomId,
            data
        );

        // DB 작업이 성공한 뒤 알림을 전송한다.
        // 알림 전송 실패가 기존 REST 요청을 실패시키지 않도록 한다.
        try {

            messagingTemplate.convertAndSend(
                "/topic/rooms/" + roomId + "/events",
                dto
            );

            System.out.println(
                "[Room " + roomId + "] " + type + " " + data
            );

        } catch (RuntimeException e) {

            System.err.println(
                "방 이벤트 전송 실패: " + e.getMessage()
            );
        }
    }
    
    /*
    
 // 대기실 연결 종료 시 자동 퇴장
    public synchronized void disconnectPlayer(int roomId, Player player) throws SQLException {

        Room room = rooms.get(roomId);

        if (room != null
                && room.isWaiting()
                && room.getPlayers().contains(player)) {

            leaveRoom(roomId, player);
        }
    }
    */
}
