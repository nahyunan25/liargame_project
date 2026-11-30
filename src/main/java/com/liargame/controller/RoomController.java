
package com.liargame.controller;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.*;

import com.liargame.dto.CreateRoomDto;
import com.liargame.dto.JoinRoomDto;
import com.liargame.dto.RoomDto;
import com.liargame.model.Player;
import com.liargame.model.Room;
import com.liargame.service.RoomService;

// 방과 관련된 클라이언트의 HTTP 요청을 처리하는 Controller
// 방 생성, 입장, 퇴장, 조회 및 게임 시작 요청을 RoomService에 전달



@RestController
@RequestMapping("/rooms")
public class RoomController {

    private final RoomService roomService;


    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }



    // 방 생성

    // 로비에서 사용자가 방 생성 버튼을 누르면 호출된다.

    // HTTP Session에 저장된 현재 사용자의 Player 객체를 가져온다.
    // 해당 Player가 새로 생성되는 방의 방장이 된다.

    // 방생성 정보를 CreateRoomDto 객체로 변환한다.
    // 반환값: 새롭게 생성된 방의 번호(roomId)

    @PostMapping
    public int createRoom(
            @SessionAttribute("player") Player player,
            @RequestBody CreateRoomDto dto)
            throws SQLException {

        // RoomService에 방 생성 요청
        // 방 정보를 DB에 저장하고 새로운 Room 객체를 생성한다.
        Room room = roomService.createRoom(player, dto);

        // 생성된 방의 번호를 클라이언트에게 반환한다.
        // 클라이언트는 해당 번호를 이용하여 대기실로 이동한다.

        return room.getRoomId();
    }


    // 방 입장

    // 로비에서 기존 방의 입장 버튼을 누르면 호출된다.

    @PostMapping("/join")
    public boolean joinRoom(
            @SessionAttribute("player") Player player,
            @RequestBody JoinRoomDto dto)
            throws SQLException {

        // 실제 입장 조건 검사는 RoomService에서 수행한다.

        // 입장에 성공하면 RoomService에서 참가자를 추가하고,
        // DB의 현재 참가 인원수를 갱신한다.
        return roomService.joinRoom(
            dto.getRoomId(), 
            player,  
            dto.getPassword()
        );
    }


    // 방 퇴장

    // 대기실에서 방 나가기 버튼을 누르거나 , 뒤로가기 후 퇴장을 확인하면 호출된다.


    @PostMapping("/{roomId}/leave")
    public void leaveRoom(
            @PathVariable("roomId") int roomId,
            @SessionAttribute("player") Player player)
            throws SQLException {

        // RoomService에 현재 플레이어의 퇴장을 요청한다.
    	
        // RoomService에서 처리하는 내용:
        // 1. 방의 참가자 목록에서 Player 제거
        // 2. 방장이 퇴장한 경우 새로운 방장 지정
        // 3. 모든 참가자가 퇴장한 경우 방 삭제
        // 4. DB의 현재 참가 인원수 갱신
        // 5. WebSocket을 통한 변경 사항 알림

        roomService.leaveRoom(roomId, player);

        // 클라이언트는 요청이 정상적으로 완료되면
        // 대기실에서 로비 화면으로 이동한다.
    }


    // 특정 방 상세 정보 조회

    // 대기실 최초 접속 또는 방 정보 변경 시 호출된다.
    // 해당 방에 대한 정보뿐만 아니라 현재 플레이어와
    // 관련된 정보도 함께 반환한다.
    //
    // 반환값: 방 상세 정보를 담은 Map 객체
    // 클라이언트에게 JSON 형식으로 전달된다.

    @GetMapping("/{roomId}")
    public Map<String, Object> getRoomInfo(
            @PathVariable("roomId") int roomId,
            @SessionAttribute("player") Player player) {


        // waitingRoom.js에서는 이 정보를 이용하여
        // 참가자 목록, 본인 표시, 방장 표시,
        // 게임 시작 버튼 등을 갱신한다.

        return roomService.getRoomInfo(roomId, player);
    }


    // 전체 방 목록 조회
    // ========================================

    // 요청 방식: GET /rooms
    // 반환값: 전체 방 정보를 담은 RoomDto 리스트

    @GetMapping
    public List<RoomDto> getRoomList()
            throws SQLException {

        List<RoomDto> result = roomService.getRoomList();

        /*
        System.out.println(
            "방 개수: " +
            (result == null ? "null" : result.size())
        );

        // 조회한 방 목록을 클라이언트에게 반환한다.
        // lobby.js에서 반환된 데이터를 이용해 방 목록을 출력한다.
        /// 
       
         */
        return result;
    }


    // ========================================
    // 게임 시작
    // ========================================

    // 요청 방식: POST /rooms/{roomId}/start
    // 예: POST /rooms/1/start
    //
    // 대기실에서 방장이 게임 시작 버튼을 누르면 호출된다.
    //
    // 반환값:
    // true  : 게임 시작 처리 성공
    // false : 게임 시작 조건을 충족하지 못함

    @PostMapping("/{roomId}/start")
    public boolean startGame(
            @PathVariable("roomId") int roomId,
            @SessionAttribute("player") Player player)
            throws SQLException {

        // RoomService에서 게임 시작 조건을 검사한다.
        // - 요청한 플레이어가 방장인지
        // - 최소 참가 인원(3명)을 충족하는지
        // - 현재 방이 WAITING 상태인지
        // - 그 외 게임 시작 제한 조건을 충족하는지

        // 게임 시작 조건을 충족하면
        // 1. Room의 상태를 PLAYING으로 변경
        // 2. DB의 방 상태 갱신
        // 3. WebSocket으로 GAME_START 이벤트 전송

        // GAME_START 이벤트를 수신한 참가자들은
        // 대기실에서 게임 화면으로 이동한다.
        return roomService.startGame(roomId, player);
    }
}
