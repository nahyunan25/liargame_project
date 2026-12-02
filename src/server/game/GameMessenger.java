package server.game;

import java.util.ArrayList;
import java.util.List;

import common.GameMode;
import common.Player;
import common.Role;

public class GameMessenger {
	//==============소켓 서버 메시지==================
		private List<Player> players = new ArrayList<>();   // 이번 게임 참가자
	
		// 게임 시작 시 참가자 등록
		public void setPlayers(List<Player> players) {
			this.players = players;
		}
		
		public void broadcast(List<Player> players, String msg) { //참가자 모두에게
			if(!msg.startsWith("PHASE:")) {
				System.out.println(msg);
			}
			for (Player p : players) {
		        if (p.isConnected()) p.send(msg);
		    }
		}

		public void sendTo(Player player, String msg) { //한 사람한테만
			player.send(msg);
		}	
		
		public void sendRoles(GameMode mode, String category, String keyword, String foolKeyword) {
			for (Player p : players) {
				boolean liar = (p.getRole() == Role.LIAR);

				if (mode == GameMode.FOOL) {   // 바보 모드: 라이어도 (다른) 제시어를 받음
					sendTo(p, "주제: " + category + " / 제시어: " + (liar ? foolKeyword : keyword));
				} else if (liar) {
					sendTo(p, "주제: " + category + " / 당신은 라이어입니다!");
				} else {
					sendTo(p, "주제: " + category + " / 제시어: " + keyword);
				}
			}
		}
}
