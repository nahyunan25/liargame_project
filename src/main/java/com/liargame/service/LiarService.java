package com.liargame.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.liargame.messaging.GameMessenger;
import com.liargame.model.*;

public class LiarService {
	private List<Player> liars;
	private List<Player> foundLiars = new ArrayList<>();
	private List<Player> guessedPlayers = new ArrayList<>();
	private String keyword;
	private Player target;
	private String answer;
	private final GameMessenger messenger;
	
	public LiarService(GameMessenger messenger) {
		this.messenger = messenger;
	}
	
	public void setLiarManager(List<Player> liars, String keyword) {
		this.liars = liars;
		this.keyword = keyword;
		foundLiars.clear();
		guessedPlayers.clear();
	}
	
	//=============GameManager가 호출하는 부분=============
	public boolean isLiar(Player target) {  //지목한 사람이 라이어인지
		if (target.getRole() == Role.LIAR) return true;
		else return false;
	};
	
	public boolean reveal(Player target) {
		target.setStatus(PlayerStatus.REVEALED_LIAR);
		foundLiars.add(target);
		return isAllLiarsFound(foundLiars, liars.size());
	}
	
	public boolean hasGuessed(Player player) {
		return guessedPlayers.contains(player);
	}
	
	public void announceLiarCount(int roomId) {
		messenger.broadcast(roomId, "NOTICE", Map.of("message", "이번 게임의 라이어는 " + liars.size() + "명입니다."));
	}
	
	public GuessResult handleLiarGuess(Player player, String answer) {
		if(hasGuessed(player)) {
			return GuessResult.WAITING; //다른 라이어 Waiting
		}
		guessedPlayers.add(player);
		
		if(checkLiarGuess(answer, keyword)) {
			return GuessResult.LIAR_WIN;
		}
		
		if(guessedPlayers.size() == liars.size()) {
			return GuessResult.CITIZEN_WIN;
		}
		return GuessResult.WAITING; //라이어 waiting
	}

	public int remainingLiarCount() {
		return liars.size() - foundLiars.size();
	}
	
	//=============내부 코드===================
	private boolean checkLiarGuess(String answer, String keyword) {  //라이어가 입력한 답이 맞는지
		if (answer.equals(keyword)) return true;
		else return false;
	};
	
	private boolean isAllLiarsFound(List<Player> foundLiayers, int liarCount) {
		if (foundLiayers.size() == liarCount) return true;
		else return false;
	};
	
}