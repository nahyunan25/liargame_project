package com.liargame.service;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.liargame.config.GameConfig;
import com.liargame.dto.KeywordDto;
import com.liargame.messaging.GameMessenger;
import com.liargame.model.Game;
import com.liargame.model.GameMode;
import com.liargame.model.GamePhase;
import com.liargame.model.Player;
import com.liargame.model.PlayerStatus;
import com.liargame.model.Role;
import com.liargame.model.Room;
import com.liargame.repository.GameRepository;
import com.liargame.model.GuessResult;
import com.liargame.messaging.SessionRegistry;

@Service
public class GameService {

	private GameRepository gameRepository;
	private RoleAssigner roleAssigner;
	private ChatService chatService;
	private PickRandom pickRandom;
	private GameMessenger messenger;
	private final VoteService voteService;
	private final LiarService liarService;
	private final RoomService roomService;
	private final SessionRegistry sessionRegistry;
	private final Map<Integer, TurnTimer> timers = new ConcurrentHashMap<>();
	
	public GameService(GameRepository gameRepository, RoleAssigner roleAssigner, ChatService chatService,
			PickRandom pickRandom, GameMessenger messenger, RoomService roomService, VoteService voteService, LiarService liarService, SessionRegistry sessionRegistry) {
		this.gameRepository = gameRepository;
		this.roleAssigner = roleAssigner;
		this.chatService = chatService;
		this.pickRandom = pickRandom;
		this.messenger = messenger;
		this.roomService = roomService;
		this.voteService = voteService;
		this.liarService = liarService;
		this.sessionRegistry = sessionRegistry;
	}

	public void setGame(Game game) throws SQLException {
		game.setMaxRound(GameConfig.getMaxRound(game.getPlayers().size()));
		game.setLiars(roleAssigner.assign(game.getPlayers()));

		KeywordDto selected = pickRandom.pick(game.getDifficulty().name());
		game.setCategory(selected.getCategory());
		game.setKeyword(selected.getKeyword());

		game.setFoolKeyword(null);
		if (game.getGameMode() == GameMode.FOOL) {
			game.setFoolKeyword(pickRandom.pickOtherKeyword(selected));
		}

		liarService.setLiarManager(game);
	}
	

	// 게임 화면 입장
	// 대기실에서 방장이 시작 → RoomService가 GAME_START(STOMP) → 각자 게임 화면으로 이동
	// → 게임 화면이 /ws에 접속해서 JOIN_GAME을 보냄 → 사람(봇 제외)이 모두 들어오면 게임 시작
	// (모두 들어오기 전에 시작하면 늦게 들어온 사람은 역할 안내를 못 받음)
	public synchronized void joinGame(Player player, Integer roomId) {
		if (roomId == null) return;

		Room room = roomService.getRoom(roomId);
		if (room == null || !room.getPlayers().contains(player)) {
			messenger.sendTo(player, "ERROR", roomId, Map.of("message", "이 방의 참가자가 아닙니다."));
			return;
		}

		sessionRegistry.joinRoom(roomId, player);

		// 이미 진행 중인 게임이 있으면 새로 시작하지 않음
		Game running = gameRepository.findByRoomId(roomId);
		if (running != null && running.getPhase() != GamePhase.WAITING && running.getPhase() != GamePhase.RESULT) {
			return;
		}

		// 봇을 뺀 참가자가 모두 게임 화면에 접속했는지
		List<Player> members = room.getPlayers();
		Set<Player> joined = sessionRegistry.getRoomPlayerIds(roomId);
		long humans = members.stream().filter(p -> !p.isBot()).count();
		long arrived = members.stream().filter(p -> !p.isBot() && joined.contains(p)).count();

		messenger.broadcast(roomId, "NOTICE", Map.of("message", "게임 화면 접속 " + arrived + " / " + humans));

		if (arrived == humans) {
			Game game = new Game(roomId, room.getGameMode(), room.getDifficulty(), members);
			startGame(game);
		}
	}


	private List<Player> getAlivePlayers(Game game) {
		List<Player> alive = new ArrayList<>();
		for (Player p : game.getPlayers()) {
			if (p.getStatus() == PlayerStatus.ALIVE)
				alive.add(p);
		}
		
		//Player 번호 순 정렬
		for(int i = 0; i<alive.size()-1; i++) {
			for(int j = i+1; j<alive.size(); j++) {
				if(alive.get(i).getId() > alive.get(j).getId()) {
					Player temp = alive.get(i);
					alive.set(i, alive.get(j));
					alive.set(j, temp);
				}
			}
		}
		return alive;
	}

	private boolean isLiarWinByCount(Game game) {
		int liarCount = liarService.remainingLiarCount(game);
		int citizenCount = getAlivePlayers(game).size() - liarCount;
		
		return liarCount > 0 && citizenCount == liarCount;
	}

	public boolean isMaxRoundover(int round, int maxRound) {
		if (round >= maxRound)
			return true;
		else
			return false;
	}

	private void changePhase(Game game, GamePhase nextPhase) {
		game.setPhase(nextPhase);

		messenger.broadcast(game.getRoomId(), "PHASE", Map.of("phase", nextPhase.name()));
	}

	private boolean isSpectator(Game game, Player player) {
		if (player.getStatus() == PlayerStatus.DIED) {
			messenger.sendTo(player, "NOTICE", game.getRoomId(),
					Map.of("message", "탈락하여 관전 중입니다. 게임이 끝날 때까지 채팅, 투표를 할 수 없습니다."));
			return true;
		}
		return false;
	}

	private void nextRound(Game game) {
		if (isLiarWinByCount(game)) {
			messenger.broadcast(game.getRoomId(), "NOTICE", Map.of("message", "남은 시민 수와 라이어 수가 같습니다."));
			finishGame(game, Role.LIAR);
			return;
		}

		if (isMaxRoundover(game.getRound(), game.getMaxRound())) {
			finishGame(game, Role.LIAR);
			return;
		}

		game.setRound(game.getRound() + 1);

		messenger.broadcast(game.getRoomId(), "ROUND_START", Map.of("round", game.getRound(), "maxRound",
				game.getMaxRound(), "message", game.getRound() + "라운드 시작!"));
		changePhase(game, GamePhase.CHATTING);
		chatService.startChat(game, getAlivePlayers(game));
		startTurn(game);
	}

	private void finishGame(Game game, Role winner) {
		stopTimer(game);
		changePhase(game, GamePhase.RESULT);

		String liarIds = "";
		for (int i = 0; i < game.getLiars().size(); i++) {
			Player liar = game.getLiars().get(i);
			liarIds += "Player" + liar.getId() + " ";
		}

		String winnerMessage;

		if (winner == Role.LIAR) {
			winnerMessage = "라이어 승리";
		} else {
			winnerMessage = "시민 승리";
		}

		String resultMessage = winnerMessage + " / 라이어: " + liarIds + "/제시어: " + game.getKeyword();

		messenger.broadcast(game.getRoomId(), "GAME_RESULT", Map.of("winner", winner.name(), "liarIds", liarIds,
				"keyword", game.getKeyword(), "message", "==== 게임 종료 ====\n" + resultMessage));

		for (int i = 0; i < game.getPlayers().size(); i++) {
			Player player = game.getPlayers().get(i);
			player.setChoosingRemain(true);

			messenger.sendTo(player, "REMAIN_CHOICE", game.getRoomId(), Map.of("message", "다시하기 또는 종료하기를 선택해주세요."));
		}
		
		try {
			roomService.returnToWaiting(game.getRoomId());
		} catch(SQLException e) {
			e.printStackTrace();
		}
	}
	
	public void handleRemain(Integer roomId, Player player) {
		if(roomId == null) {
			return;
		}
		Game game = gameRepository.findByRoomId(roomId);
		
		if(game == null) {
			return;
		}
		
		synchronized(game) {
			if(!game.getPlayers().contains(player)) {
				return;
			}
			
			if(game.getPhase() != GamePhase.RESULT) {
				return;
			}
			
			if(!player.isChoosingRemain()) {
				return;
			}
			
			player.resetForNewGame();
			player.setChoosingRemain(false);
			
			messenger.sendTo(player, "PHASE", roomId, Map.of("phase", "WAITING"));
			messenger.sendTo(player, "NOTICE", roomId, Map.of("message", "대기실로 이동했습니다."));
		}
	}

	public void handleLeave(Integer roomId, Player player) {
		if(roomId == null) {
			return; 
		}
		
		Game game = gameRepository.findByRoomId(roomId);
		
		if(game == null) {
			return;
		}
		
		synchronized(game) {
			if(!game.getPlayers().contains(player)) {
				return;
			}
			
			if(game.getPhase() != GamePhase.RESULT) {
				return;
			}
			
			if(!player.isChoosingRemain()) {
				return;
			}
			
			try {
				roomService.leaveRoom(roomId, player);
			} catch(SQLException e) {
				e.printStackTrace();
				messenger.sendTo(player, "ERROR", roomId, Map.of("message", "방 퇴장에 실패했습니다."));
				return;
			}
			
			player.resetForNewGame();
			player.setChoosingRemain(false);
			
			messenger.sendTo(player, "LEAVE_ACCEPTED", roomId, Map.of("message", "방에서 퇴장했습니다." ));
			
			if(roomService.getRoom(roomId) == null) {
				removeGame(roomId);
			}
		}
	}
	public void startTurn(Game game) {
		Player player = chatService.getTurnPlayer(game);

		startTimer(game, GameConfig.CHAT_TIME);
		
		String turnMessage = "Player" + player.getId() + "의 차례입니다.(" + GameConfig.CHAT_TIME + "초)";

		messenger.broadcast(game.getRoomId(), "TURN_START",
				Map.of("playerId", player.getId(), "seconds", GameConfig.CHAT_TIME, "message", turnMessage));
	}

	public void sendRoles(Game game) {
		for (Player p : game.getPlayers()) {
			p.setStatus(PlayerStatus.ALIVE);

			if (game.getGameMode() == GameMode.FOOL) {
				String playerKeyword;

				if (p.getRole() == Role.LIAR) {
					playerKeyword = game.getFoolKeyword();
				} else {
					playerKeyword = game.getKeyword();
				}

				messenger.sendTo(p, "ROLE_INFO", game.getRoomId(),
						Map.of("category", game.getCategory(), "keyword", playerKeyword));
			} else {
				if (p.getRole() == Role.LIAR) {
					messenger.sendTo(p, "ROLE_INFO", game.getRoomId(),
							Map.of("category", game.getCategory(), "role", p.getRole().name()));
				} else {
					messenger.sendTo(p, "ROLE_INFO", game.getRoomId(), Map.of("category", game.getCategory(), "role",
							p.getRole().name(), "keyword", game.getKeyword()));
				}
			}
		}
	}

	public void startGame(int roomId) {
		Room room = roomService.getRoom(roomId);
		
		if(room == null) {
			return;
		}
		
		Game game = new Game(roomId, room.getGameMode(), room.getDifficulty(), room.getPlayers());
		startGame(game);
	}
	
	public void startGame(Game game) {
		synchronized (game) {
			if (game.getPhase() != GamePhase.WAITING) {
				return;
			}

			try {
				setGame(game);
			} catch (SQLException e) {
				e.printStackTrace();

				try {
					roomService.returnToWaiting(game.getRoomId());
				} catch(SQLException ex) {
					ex.printStackTrace();
				}
				
				changePhase(game, GamePhase.WAITING);

				messenger.broadcast(game.getRoomId(), "ERROR", Map.of("message", "제시어를 불러오지 못했습니다. 다시 시작해주세요."));
				return;
			}
			gameRepository.save(game);
			sendRoles(game);

			List<Integer> playerIds = new ArrayList<>();

			for (Player p : game.getPlayers()) {
				playerIds.add(p.getId());
			}
			messenger.broadcast(game.getRoomId(), "GAME_START",
					Map.of("playerIds", playerIds, "gameMode", game.getGameMode().name()));
			liarService.announceLiarCount(game);
			game.setRound(0);
			nextRound(game);
		}
	}

	public void handleChat(Integer roomId, Player player, String text) {
		if (roomId == null) {
			return;
		}

		Game game = gameRepository.findByRoomId(roomId);

		if (game == null) {
			return;
		}

		synchronized (game) {
			if (!game.getPlayers().contains(player)) {
				return;
			}

			if (isSpectator(game, player)) {
				return;
			}

			if (game.getPhase() != GamePhase.CHATTING) {
				return;
			}

			if (player.getStatus() != PlayerStatus.ALIVE) {
				return;
			}

			if (text == null || text.trim().isEmpty()) {
				return;
			}

			String errorMessage = chatService.handleChat(game, player, text);

			if (errorMessage != null) {
				messenger.sendTo(player, "ERROR", roomId, Map.of("message", errorMessage));

				return;
			}

			stopTimer(game);

			messenger.broadcast(roomId, "CHAT", Map.of("playerId", player.getId(), "text", text));
			boolean finished = chatService.nextTurn(game);

			if (finished) {
				chatEnd(game);
			} else {
				startTurn(game);
			}
		}
	}

	private void chatEnd(Game game) {
		startVote(game);
	}

	private void startVote(Game game) {
		List<Player> candidates = getAlivePlayers(game);
		List<Player> voters = new ArrayList<>();

		for (Player p : candidates) {
			if (!p.isBot()) {
				voters.add(p);
			}
		}

		voteService.startVote(game, voters, candidates);
		changePhase(game, GamePhase.VOTING);

		List<Integer> candidateIds = new ArrayList<>();

		for (Player p : candidates) {
			candidateIds.add(p.getId());
		}

		messenger.broadcast(game.getRoomId(), "VOTE_START", Map.of("candidateIds", candidateIds, "seconds",
				GameConfig.VOTE_TIME, "message", "투표를 시작합니다! (" + GameConfig.VOTE_TIME + "초)"));
		startTimer(game, GameConfig.VOTE_TIME);
	}

	private void startLiarGuessing(Game game) {
		changePhase(game, GamePhase.LIAR_GUESSING);

		List<Integer> liarIds = new ArrayList<>();

		for (Player liar : game.getLiars()) {
			liarIds.add(liar.getId());
		}

		messenger.broadcast(game.getRoomId(), "LIAR_GUESS_START",
				Map.of("liarIds", liarIds, "seconds", GameConfig.LIAR_GUESS_TIME, "message",
						"라이어가 모두 밝혀졌습니다! 라이어는 제시어를 맞혀주세요. (" + GameConfig.LIAR_GUESS_TIME + "초)"));
		startTimer(game, GameConfig.LIAR_GUESS_TIME);
	}

	public void handleVote(Integer roomId, Player voter, Integer targetId) {
		if (roomId == null) {
			return;
		}

		Game game = gameRepository.findByRoomId(roomId);

		if (game == null) {
			return;
		}

		synchronized (game) {
			if (!game.getPlayers().contains(voter)) {
				return;
			}

			if (isSpectator(game, voter)) {
				return;
			}

			if (game.getPhase() != GamePhase.VOTING) {
				return;
			}

			if (voter.getStatus() != PlayerStatus.ALIVE || voter.isBot()) {
				return;
			}

			if (targetId == null) {
				messenger.sendTo(voter, "ERROR", roomId, Map.of("message", "의심가는 플레이어 번호를 입력해주세요."));
				return;
			}

			voteService.handleVote(game, voter, targetId.intValue());
			
			if(voteService.isAllVoted(game)) {
				messenger.broadcast(roomId, "NOTICE", Map.of("message", "모든 플레이어가 투표를 완료했습니다."));
				
				voteEnd(game,voteService.getTopVoted(game));
			}

		}
	}

	public void handleLiarGuess(Integer roomId, Player player, String answer) {
		if (roomId == null) {
			return;
		}

		Game game = gameRepository.findByRoomId(roomId);

		if (game == null) {
			return;
		}

		synchronized (game) {
			if (!game.getPlayers().contains(player)) {
				return;
			}

			if (isSpectator(game, player)) {
				return;
			}

			if (game.getPhase() != GamePhase.LIAR_GUESSING) {
				return;
			}

			if (player.getRole() != Role.LIAR) {
				messenger.sendTo(player, "ERROR", roomId, Map.of("message", "라이어만 정답을 입력할 수 있습니다."));
				return;
			}

			if (answer == null || answer.trim().isEmpty()) {
				messenger.sendTo(player, "ERROR", roomId, Map.of("message", "정답을 입력해주새요."));
				return;
			}
			
			if(liarService.hasGuessed(game, player)) {
				messenger.sendTo(player, "ERROR", roomId, Map.of("message", "이미 정답을 입력했습니다."));
				return;
			}
			
			messenger.broadcast(roomId, "NOTICE", Map.of("message", "Player" + player.getId() + "의 추측: " + answer));
			
			GuessResult result = liarService.handleLiarGuess(game, player, answer);
			messenger.sendTo(player, "GUESS_ACCEPTED", roomId, Map.of("message", "정답을 입력하였습니다."));
			
			if(result == GuessResult.LIAR_WIN) {
				finishGame(game,Role.LIAR);
			} else if (result == GuessResult.CITIZEN_WIN) {
				finishGame(game, Role.CITIZEN);
			} else {
				messenger.broadcast(roomId, "NOTICE", Map.of("message", "오답입니다. 다른 라이어의 답을 기다리는 중입니다."));
			}
		}
	}

	private void voteEnd(Game game, List<Player> topVoted) {
		stopTimer(game);
		startVoteResult(game, topVoted);
	}

	private void startVoteResult(Game game, List<Player> topVoted) {
		if (topVoted.size() != 1) {
			messenger.broadcast(game.getRoomId(), "VOTE_RESULT", Map.of("message", "동률. 다음 라운드 진행"));
			nextRound(game);
			return;
		}

		Player target = topVoted.get(0);
		
		messenger.broadcast(game.getRoomId(), "NOTICE", Map.of("message", "최다 득표자: Player" + target.getId()));

		if(liarService.isLiar(target)) {
			messenger.broadcast(game.getRoomId(), "VOTE_RESULT", Map.of("targetId", target.getId(),"status","REVEALED_LIAR", "message", "Player" + target.getId() + "은(는) 라이어였습니다."));
			
			if(liarService.reveal(game, target)) {
				startLiarGuessing(game);
			}else {
				nextRound(game);
			}

		} else {
			messenger.broadcast(game.getRoomId(), "VOTE_RESULT", Map.of("targetId", target.getId(), "status", "DIED", "message", "Player" + target.getId() + "은(는) 시민이었습니다."));
			target.setStatus(PlayerStatus.DIED);
			nextRound(game);
		}

	}

	private void timeOut(Game game) {
		synchronized (game) {
			switch (game.getPhase()) {
			case CHATTING:
			    Player player = chatService.getTurnPlayer(game);

			    messenger.broadcast(game.getRoomId(), "NOTICE",
			        Map.of("message", "Player" + player.getId()
			            + "의 발언 시간이 초과되었습니다."));

			    boolean finished = chatService.timeOut(game);

				if (finished) {
					chatEnd(game);
				} else {
					startTurn(game);
				}

				break;

			case VOTING:
				messenger.broadcast(game.getRoomId(), "NOTICE", Map.of("message", "투표 시간 종료!"));
				voteEnd(game,voteService.getTopVoted(game));
				break;
				

			case LIAR_GUESSING:
				messenger.broadcast(game.getRoomId(), "NOTICE", Map.of("message", "정답 시간 종료!"));
				finishGame(game, Role.CITIZEN);
				break;

			default:
				break;
			}
		}
	}

	private void stopTimer(Game game) {
		synchronized (game) {
			TurnTimer timer = timers.remove(game.getRoomId());
			if (timer != null) {
				timer.stop();
			}
		}
	}

	private void startTimer(Game game, int seconds) {
		synchronized (game) {
			stopTimer(game);

			TurnTimer timer = new TurnTimer(new Runnable() {
				@Override
				public void run() {
					synchronized (game) {
						TurnTimer currentTimer = timers.get(game.getRoomId());
						if (currentTimer == null) {
							return;
						}
						if (!currentTimer.isCurrentThread()) {
							return;
						}

						timers.remove(game.getRoomId());
						timeOut(game);
					}
				}
			});

			timers.put(game.getRoomId(), timer);
			timer.start(seconds);
		}
	}

	public void removeGame(Integer roomId) {
		if (roomId == null) {
			return;
		}
		Game game = gameRepository.findByRoomId(roomId);

		if (game == null) {
			return;
		}

		synchronized (game) {
			stopTimer(game);
			gameRepository.deleteByRoomId(roomId);
		}
	}

}
