package com.liargame.dto;

import com.liargame.model.Difficulty;
import com.liargame.model.GameMode;
import com.liargame.model.RoomState;

// 로비 방 목록 응답용 (브라우저로 나가는 정보만 담음 → 비밀번호 없음)
public class RoomListDto {

	private final int roomId;
	private final String title;
	private final GameMode gameMode;
	private final Difficulty difficulty;
	private final int maxPlayers;
	private final int currentPlayers;
	private final boolean isPublic;
	private final RoomState state;

	public RoomListDto(RoomDto room) {
		this.roomId = room.getRoomId();
		this.title = room.getTitle();
		this.gameMode = room.getGameMode();
		this.difficulty = room.getDifficulty();
		this.maxPlayers = room.getMaxPlayers();
		this.currentPlayers = room.getCurrentPlayers();
		this.isPublic = room.isPublic();
		this.state = room.getState();
	}

	public int getRoomId() { return roomId; }
	public String getTitle() { return title; }
	public GameMode getGameMode() { return gameMode; }
	public Difficulty getDifficulty() { return difficulty; }
	public int getMaxPlayers() { return maxPlayers; }
	public int getCurrentPlayers() { return currentPlayers; }
	public boolean isPublic() { return isPublic; }
	public RoomState getState() { return state; }
}
