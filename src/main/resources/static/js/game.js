"use strict";

(() => {
    const element = (id) => document.getElementById(id);

	const screens = [
	    "waiting-screen",
	    "chat-screen",
	    "vote-screen",
	    "vote-result-screen",
	    "guess-screen",
	    "result-screen"
	];
    const parameters = new URLSearchParams(location.search);
    const rawRoomId = parameters.get("roomId");

    let roomId = null;

    if (rawRoomId !== null && rawRoomId.trim() !== "") {
        const parsedRoomId = Number(rawRoomId);

        if (Number.isInteger(parsedRoomId) && parsedRoomId > 0) {
            roomId = parsedRoomId;
        }
    }
	
	// TODO: 방 관리 및 통신 코드 통합 후 방별 Player 번호 적용
	// 서버 고유 ID와 화면 표시용 Player 번호 구분 필요

    let myPlayerId = null;
    let phase = "WAITING";
    let currentPlayerId = null;
    let myRole = null;
    let category = "-";

    let chatPending = false;
    let votePending = false;
    let guessPending = false;
    let hasVoted = false;
    let hasGuessed = false;

    let clockInterval = null;
    let clockDeadline = null;

    const knownPlayers = new Map();

    function showScreen(screenId) {
        for (const id of screens) {
            element(id).hidden = id !== screenId;
        }
    }

    function showNotice(message, isError = false) {
        const notice = element("notice");

        notice.textContent = message;
        notice.classList.toggle("error", isError);
        notice.hidden = !message;
    }

    function stopClock() {
        if (clockInterval !== null) {
            clearInterval(clockInterval);
        }

        clockInterval = null;
        clockDeadline = null;
        element("remaining-time").textContent = "-";
    }

    function remainingSeconds() {
        if (clockDeadline === null) {
            return 0;
        }

        return Math.max(
            0,
            Math.ceil((clockDeadline - performance.now()) / 1000)
        );
    }

    function clockHasTime() {
        return clockDeadline !== null && remainingSeconds() > 0;
    }

    function startClock(seconds) {
        stopClock();

        const duration = Number(seconds);

        if (!Number.isFinite(duration) || duration <= 0) {
            updateInputs();
            return;
        }

        clockDeadline = performance.now() + duration * 1000;

        function updateClock() {
            const remaining = remainingSeconds();

            element("remaining-time").textContent = remaining;
            updateInputs();

            if (remaining === 0 && clockInterval !== null) {
                clearInterval(clockInterval);
                clockInterval = null;

                // 화면에서는 시간을 표시하고 입력만 막습니다.
                // 다음 단계로 넘어갈지는 서버 메시지로 결정합니다.
            }
        }

        updateClock();
        clockInterval = setInterval(updateClock, 200);
    }

    function updateInputs() {
        const canChat =
            phase === "CHATTING" &&
            currentPlayerId === myPlayerId &&
            !chatPending &&
            clockHasTime();

        element("chat-input").disabled = !canChat;
        element("chat-send").disabled = !canChat;

        const canVote =
            phase === "VOTING" &&
            !hasVoted &&
            !votePending &&
            clockHasTime();

        let selectedCandidate = false;
        let availableCandidate = false;

        const radios = document.querySelectorAll(
            'input[name="vote-target"]'
        );

        for (const radio of radios) {
            const isMe = Number(radio.value) === myPlayerId;

            radio.disabled = !canVote || isMe;

            if (!radio.disabled) {
                availableCandidate = true;
            }

            if (radio.checked && !radio.disabled) {
                selectedCandidate = true;
            }
        }

        element("vote-submit").disabled =
            !canVote ||
            !availableCandidate ||
            !selectedCandidate;

        const canGuess =
            phase === "LIAR_GUESSING" &&
            myRole === "LIAR" &&
            !hasGuessed &&
            !guessPending &&
            clockHasTime();

        element("guess-input").disabled = !canGuess;
        element("guess-submit").disabled = !canGuess;
    }

    function addPlayer(playerId) {
        const id = Number(playerId);

        if (Number.isInteger(id) && id > 0) {
            knownPlayers.set(id, true);
        }
    }

    function renderPlayers() {
        const list = element("player-list");
        list.replaceChildren();

        const ids = Array.from(knownPlayers.keys());
        ids.sort((a, b) => a - b);

        for (const id of ids) {
            const item = document.createElement("li");

            item.textContent =
                "Player" + id + (id === myPlayerId ? " (나)" : "");

            item.classList.toggle("current", id === currentPlayerId);
            list.appendChild(item);
        }
    }

    function addChat(playerId, text) {
        const entry = document.createElement("p");
        entry.className = "chat-entry";

        const author = document.createElement("strong");
        author.textContent = "Player" + playerId + ": ";

        const content = document.createElement("span");
        content.textContent = text;

        entry.append(author, content);
        entry.classList.toggle(
            "mine",
            Number(playerId) === myPlayerId
        );

        const log = element("chat-log");
        log.appendChild(entry);
        log.scrollTop = log.scrollHeight;
    }
	
	function addNotice(message) {
	    const entry = document.createElement("p");

	    entry.className = "chat-entry";
	    entry.textContent = "[시스템] " + message;

	    const log = element("chat-log");

	    log.appendChild(entry);
	    log.scrollTop = log.scrollHeight;
	}
	

    function setPhase(nextPhase) {
        const previousPhase = phase;
        phase = nextPhase;

        if (previousPhase !== nextPhase) {
            stopClock();
        }

        switch (phase) {
            case "WAITING":
                currentPlayerId = null;
                showScreen("waiting-screen");
                element("turn-message").textContent =
                    "게임 시작을 기다리고 있습니다.";
                break;

            case "CHATTING":
                if (previousPhase !== "CHATTING") {
                    currentPlayerId = null;
                    chatPending = false;
                }

                showScreen("chat-screen");
                break;

            case "VOTING":
                currentPlayerId = null;
                showScreen("vote-screen");
                element("turn-message").textContent =
                    "라이어로 의심되는 사람에게 투표해주세요.";
                break;

            case "LIAR_GUESSING":
                currentPlayerId = null;
                showScreen("guess-screen");
                element("turn-message").textContent =
                    "라이어의 정답을 기다리고 있습니다.";
                break;

            case "RESULT":
                currentPlayerId = null;
                showScreen("result-screen");
                element("turn-message").textContent = "게임 종료";
                break;
        }

        updateInputs();
        renderPlayers();
    }

    function renderVoteCandidates(candidateIds) {
        const container = element("vote-candidates");
        container.replaceChildren();

        let includesMe = false;

        for (const value of candidateIds) {
            const id = Number(value);

            if (!Number.isInteger(id)) {
                continue;
            }

            addPlayer(id);

            if (id === myPlayerId) {
                includesMe = true;
            }

            const label = document.createElement("label");
            label.className = "vote-option";
            label.classList.toggle("disabled", id === myPlayerId);

            const radio = document.createElement("input");
            radio.type = "radio";
            radio.name = "vote-target";
            radio.value = String(id);
            radio.disabled = true;
            radio.addEventListener("change", updateInputs);

            const text = document.createElement("span");
            text.textContent =
                "Player" + id + (id === myPlayerId ? " (나)" : "");

            label.append(radio, text);
            container.appendChild(label);
        }

        // 현재 규칙에서는 투표 가능한 사람과 후보가 모두 ALIVE입니다.
        if (!includesMe) {
            element("vote-status").textContent =
                "관전 중입니다. 투표 결과를 기다려주세요.";

            hasVoted = true;
        }

        renderPlayers();
    }

	function handleRoleInfo(data) {
	    resetGameScreen();

	    category = data.category ?? "-";

	    element("category").textContent = category;
	    element("guess-category").textContent = category;
	    element("game-info").hidden = false;

	    const hasRole = typeof data.role === "string";

	    myRole = hasRole ? data.role : null;

	    element("game-mode").textContent =
	        hasRole ? "일반 라이어" : "바보 게임";

	    element("role-area").hidden = !hasRole;

	    element("role").textContent =
	        myRole === "LIAR" ? "라이어" : "시민";

	    const hasKeyword =
	        typeof data.keyword === "string" &&
	        data.keyword.length > 0;

	    element("keyword-area").hidden = !hasKeyword;

	    element("keyword").textContent =
	        hasKeyword ? data.keyword : "-";
	}
	
	function resetGameScreen() {
	    stopClock();

	    phase = "WAITING";
	    currentPlayerId = null;

	    chatPending = false;
	    votePending = false;
	    guessPending = false;
	    hasVoted = false;
	    hasGuessed = false;

	    element("chat-log").replaceChildren();
	    element("chat-input").value = "";
	    element("guess-input").value = "";

	    element("vote-candidates").replaceChildren();
	    element("vote-status").textContent = "";
	    element("guess-status").textContent = "";

	    element("vote-result-player").textContent = "-";
	    element("vote-result-message").textContent = "";

	    element("result-title").textContent = "게임 종료";
	    element("result-message").textContent = "";
	    element("result-details").textContent = "";

	    element("result-actions").hidden = true;
	    element("result-action-note").hidden = true;
	    element("guess-form").hidden = true;

	    element("round-label").textContent = "게임 준비";
	    element("turn-message").textContent =
	        "게임 시작을 준비하고 있습니다.";

	    showNotice("");
	    showScreen("waiting-screen");
	    updateInputs();
	}

    function handleError(message) {
        if (phase === "CHATTING") {
            chatPending = false;
        }

        if (phase === "VOTING") {
            votePending = false;
        }

        if (phase === "LIAR_GUESSING") {
            guessPending = false;
        }

        showNotice(message, true);
        updateInputs();
    }

    function acceptRoomMessage(message) {
        if (
            message.roomId !== null &&
            message.roomId !== undefined
        ) {
            const messageRoomId = Number(message.roomId);

            if (!Number.isInteger(messageRoomId) || messageRoomId <= 0) {
                return false;
            }

            if (roomId === null) {
                roomId = messageRoomId;
                element("room-label").textContent = roomId + "번 방";
            }

            if (messageRoomId !== roomId) {
                return false;
            }
        }

        return true;
    }

    function handleMessage(message) {
        if (!acceptRoomMessage(message)) {
            return;
        }

        const data = message.data ?? {};

        switch (message.type) {
			case "GAME_START":
			    knownPlayers.clear();

			    if (Array.isArray(data.playerIds)) {
			        for (const playerId of data.playerIds) {
			            addPlayer(playerId);
			        }
			    }

			    currentPlayerId = null;
			    renderPlayers();

			    element("player-list-note").hidden = true;

			    element("game-mode").textContent =
			        data.gameMode === "FOOL"
			            ? "바보 게임"
			            : "일반 라이어";

			    break;
				
            case "CONNECTED":
                myPlayerId = Number(data.playerId);
                addPlayer(myPlayerId);
                renderPlayers();

                element("connection-status").textContent =
                    "연결됨 · Player" + myPlayerId;

                updateInputs();
                break;

            case "ROLE_INFO":
                handleRoleInfo(data);
                break;

            case "PHASE":
                setPhase(data.phase);
                break;

            case "ROUND_START":
                element("round-label").textContent =
                    data.round + " / " + data.maxRound + "라운드";

                showNotice(data.message ?? "");
                break;

            case "TURN_START":
                setPhase("CHATTING");

                currentPlayerId = Number(data.playerId);
                chatPending = false;
				element("chat-input").value="";

                addPlayer(currentPlayerId);
                renderPlayers();

                element("turn-message").textContent =
                    data.message ?? "발언 차례입니다.";

                startClock(data.seconds);
                updateInputs();

                if (currentPlayerId === myPlayerId) {
                    element("chat-input").focus();
                }

                break;

            case "CHAT":
                addPlayer(data.playerId);
                renderPlayers();
                addChat(data.playerId, String(data.text ?? ""));

                if (Number(data.playerId) === myPlayerId) {
                    element("chat-input").value = "";
                    chatPending = false;
                    currentPlayerId = null;
                }

                updateInputs();
                break;

            case "VOTE_START":
                setPhase("VOTING");

                hasVoted = false;
                votePending = false;

                element("vote-status").textContent =
                    "자기 자신에게는 투표할 수 없습니다.";

                renderVoteCandidates(
                    Array.isArray(data.candidateIds)
                        ? data.candidateIds
                        : []
                );

                startClock(data.seconds);
                showNotice(data.message ?? "");
                break;

				case "VOTE_RESULT":
				    stopClock();

				    currentPlayerId = null;

				    element("chat-input").disabled = true;
				    element("chat-send").disabled = true;
				    element("vote-submit").disabled = true;

				    element("vote-result-player").textContent =
				        data.targetId == null
				            ? "동률"
				            : "Player" + data.targetId;

				    element("vote-result-message").textContent =
				        data.message ?? "";

				    element("turn-message").textContent = "투표 결과";

				    showScreen("vote-result-screen");
				    break;
					
	            case "LIAR_GUESS_START":
	                setPhase("LIAR_GUESSING");
	
	                guessPending = false;
	                hasGuessed = false;
					
					const revealedLiarIds = Array.isArray(data.liarIds)
					    ? data.liarIds.map(Number)
					    : [];
	
					myRole = revealedLiarIds.includes(myPlayerId)
					    ? "LIAR"
					    : "CITIZEN";
						
	                element("guess-form").hidden = myRole !== "LIAR";
	
	                element("guess-status").textContent =
	                    myRole === "LIAR"
	                        ? "시민의 제시어를 한 번만 입력할 수 있습니다."
	                        : "라이어가 정답을 입력하고 있습니다.";
	
	                element("guess-category").textContent = category;
	
	                startClock(data.seconds);
	                showNotice(data.message ?? "");
	                break;
	
	            case "GAME_RESULT":
	                setPhase("RESULT");
	                stopClock();
	
	                element("result-title").textContent =
	                    data.winner === "LIAR"
	                        ? "라이어 승리!"
	                        : "시민 승리!";
	
	                element("result-message").textContent =
	                    data.message ?? "";
	
	                element("result-details").textContent =
	                    "라이어: " + (data.liarIds ?? "-") +
	                    " / 제시어: " + (data.keyword ?? "-");
	
	                break;
	
	            case "REMAIN_CHOICE":
	                element("result-actions").hidden = false;
	                element("result-action-note").hidden = false;
	                break;
	
				case "NOTICE":
				    showNotice(data.message ?? "");
				    addNotice(data.message ?? "");
				    break;
					
	            case "ERROR":
	                handleError(data.message ?? "요청을 처리하지 못했습니다.");
	                break;
	
	            case "PONG":
	                break;
        }
    }

    element("chat-form").addEventListener("submit", (event) => {
        event.preventDefault();

        if (element("chat-send").disabled || roomId === null) {
            return;
        }

        const text = element("chat-input").value;

        if (text.trim() === "") {
            return;
        }

        chatPending = true;
        updateInputs();

        LiarSocket.send("CHAT", roomId, { text });
    });

    element("vote-form").addEventListener("submit", (event) => {
        event.preventDefault();

        if (element("vote-submit").disabled || roomId === null) {
            return;
        }

        const selected = document.querySelector(
            'input[name="vote-target"]:checked'
        );

        if (selected === null) {
            return;
        }

        const targetId = Number(selected.value);

        votePending = true;
        element("vote-status").textContent =
            "투표 요청을 보냈습니다. 서버 응답을 기다립니다.";

        updateInputs();
        LiarSocket.send("VOTE", roomId, { targetId });

        // TODO: VoteService 연결 후 투표 완료 응답을 받아
        // hasVoted를 true로 설정하고 완료 안내 표시
    });

    element("guess-form").addEventListener("submit", (event) => {
        event.preventDefault();

        if (element("guess-submit").disabled || roomId === null) {
            return;
        }

        const answer = element("guess-input").value;

        if (answer.trim() === "") {
            return;
        }

        guessPending = true;
        element("guess-status").textContent =
            "정답 요청을 보냈습니다. 서버 판정을 기다립니다.";

        updateInputs();
        LiarSocket.send("GUESS", roomId, { answer });
		//TODO: 정답 접수 응답을 받아 hasGuessed 설정 및 제출 완료 표시

    });

    // TODO: RoomService의 퇴장 알림을 받아 참가자 목록 갱신

    // TODO: 다시하기·방 퇴장 요청 형식이 정해지면 결과 버튼 연결

    element("room-label").textContent =
        roomId === null ? "게임방" : roomId + "번 방";

    showScreen("waiting-screen");
    updateInputs();

    if (typeof LiarSocket === "undefined") {
        element("connection-status").textContent = "통신 코드 없음";
        showNotice("socket.js를 불러오지 못했습니다.", true);
        return;
    }

    LiarSocket.on("*", handleMessage);
    LiarSocket.connect();

    // TODO: 방 입장 화면과 같은 페이지·세션 흐름으로 연결
    // 주소의 roomId만으로는 서버의 방 입장이 처리되지 않습니다.
})();