package com.liargame.service;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.liargame.messaging.GameMessenger;
import com.liargame.model.*;

@Service
public class LiarService {
	
	private final GameMessenger messenger;
	
	public LiarService(GameMessenger messenger) {
		this.messenger = messenger;
	}
	
	public void setLiarManager(Game game) {
		game.getFoundLiars().clear();
		game.getGuessedPlayers().clear();
	}
	
	//=============GameManager가 호출하는 부분=============
	public boolean isLiar(Player target) {  //지목한 사람이 라이어인지
		if (target.getRole() == Role.LIAR) return true;
		else return false;
	};
	
	public boolean reveal(Game game, Player target) {
		target.setStatus(PlayerStatus.REVEALED_LIAR);
		game.getFoundLiars().add(target);
		return isAllLiarsFound(game.getFoundLiars(), game.getLiars().size());
	}
	
	public boolean hasGuessed(Game game, Player player) {
		return game.getGuessedPlayers().contains(player);
	}
	
	public void announceLiarCount(Game game) {
		messenger.broadcast(game.getRoomId(), "NOTICE", Map.of("message", "이번 게임의 라이어는 " + game.getLiars().size() + "명입니다."));
	}
	
	public GuessResult handleLiarGuess(Game game, Player player, String answer) {
		if(hasGuessed(game, player)) {
			return GuessResult.WAITING; //다른 라이어 Waiting
		}
		game.getGuessedPlayers().add(player);
		
		if(checkLiarGuess(answer, game.getKeyword())) {
			return GuessResult.LIAR_WIN;
		}
		
		if(game.getGuessedPlayers().size() == game.getLiars().size()) {
			return GuessResult.CITIZEN_WIN;
		}
		return GuessResult.WAITING; //라이어 waiting
	}

	public int remainingLiarCount(Game game) {
		return game.getLiars().size() - game.getFoundLiars().size();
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