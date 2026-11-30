package com.liargame.dto;

import com.liargame.model.*;

public class RoomDto {
	
	private int roomId;
	private Player host;
	private RoomState state;
	private String title;
	private GameMode gameMode;
	private Difficulty difficulty;
	private int maxPlayers;
	private int currentPlayers;
	private boolean isPublic;
	private String password;


	public int getRoomId() {
		return roomId;
	}
	public void setRoomId(int roomId) {
		this.roomId = roomId;
	}
	public Player getHost() {
		return host;
	}
	public void setHost(Player host) {
		this.host = host;
	}
	public RoomState getState() {
		return state;
	}
	public void setState(RoomState state) {
		this.state = state;
	}
	public String getTitle() {
		return title;
	}
	public void setTitle(String title) {
		this.title = title;
	}
	public GameMode getGameMode() {
		return gameMode;
	}
	public void setGameMode(GameMode gameMode) {
		this.gameMode = gameMode;
	}
	public Difficulty getDifficulty() {
		return difficulty;
	}
	public void setDifficulty(Difficulty difficulty) {
		this.difficulty = difficulty;
	}
	public int getMaxPlayers() {
		return maxPlayers;
	}
	public void setMaxPlayers(int maxPlayers) {
		this.maxPlayers = maxPlayers;
	}
	public boolean isPublic() {
		return isPublic;
	}
	public void setPublic(boolean isPublic) {
		this.isPublic = isPublic;
	}
	public String getPassword() {
		return password;
	}
	public void setPassword(String password) {
		this.password = password;
	}
	

	public int getCurrentPlayers() {
	    return currentPlayers;
	}

	public void setCurrentPlayers(int currentPlayers) {
	    this.currentPlayers = currentPlayers;
	}
	
	public void setState(String string) {
		// TODO Auto-generated method stub
		
	}


}