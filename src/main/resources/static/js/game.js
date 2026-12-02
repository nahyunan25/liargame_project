"use strict";

document.addEventListener("DOMContentLoaded", () => {

    const element = (id) => document.getElementById(id);

    const screens = [
        "waiting-screen",
        "chat-screen",
        "vote-screen",
        "guess-screen",
        "result-screen"
    ];

    const params = new URLSearchParams(location.search);
    const parsedRoomId = Number(params.get("roomId"));

    let roomId = Number.isInteger(parsedRoomId)
        && parsedRoomId > 0 ? parsedRoomId : null;

    let myPlayerId = null;
    let socketPlayerId = null;

    let roomRefresh = null;
    let roomLoading = false;
    let roomReady = false;
    let socketStarted = false;
    let gameStarted = false;

    let normalNavigation = false;

    let phase = "WAITING";
    let currentPlayerId = null;
    let myRole = null;
    let category = "-";

    let chatPending = false;
    let votePending = false;
    let guessPending = false;

    let hasVoted = false;
    let hasGuessed = false;

    let resultChoiceReady = false;
    let resultChoicePending = false;

    let clockInterval = null;
    let clockDeadline = null;

    const knownPlayers = new Map();
    const playerStatuses = new Map();

    let voteCandidateIds = [];
    let guessingLiarIds = [];


    // ==================== 화면 관리 ====================

    function showScreen(screenId) {

        element("game-log-panel").hidden =
            screenId === "waiting-screen";

        for (const id of screens) {
            element(id).hidden = id !== screenId;
        }
    }
    let noticeTimer = null;
    
    function showNotice(message, isError = false) {

        const notice = element("notice");

        notice.textContent = message;
        notice.classList.toggle("error", isError);
        notice.hidden = !message;

        clearTimeout(noticeTimer);
    if (message) {
        noticeTimer = setTimeout(() => {
            notice.hidden = true;
            notice.textContent = "";
        }, 3000);
    }
    }

    // 중요 이벤트는 각각 5초 동안 표시
    function showGameEvent(message) {

        if (!message) {
            return;
        }

        const entry = document.createElement("p");

        entry.className = "game-event";
        entry.textContent = message;

        element("game-events").appendChild(entry);

        setTimeout(() => {
            entry.remove();
        }, 5000);
    }

    // 정상적인 화면 이동
    function movePage(url) {

        normalNavigation = true;

        clearInterval(roomRefresh);
        stopClock();

        location.replace(url);
    }


    // ==================== 참가자 상태 ====================

    function getStatus(playerId) {

        return playerStatuses.get(Number(playerId)) ?? "ALIVE";
    }

    function getStatusLabel(status) {

        switch (status) {

            case "DIED":
                return "탈락 · 관전 중";

            case "REVEALED_LIAR":
                return "라이어 발각";

            default:
                return "참여 중";
        }
    }

    function isAlive() {

        return myPlayerId !== null
            && getStatus(myPlayerId) === "ALIVE";
    }

    function addPlayer(playerId) {

        const id = Number(playerId);

        if (!Number.isInteger(id) || id <= 0) {
            return;
        }

        knownPlayers.set(id, true);

        if (!playerStatuses.has(id)) {
            playerStatuses.set(id, "ALIVE");
        }
    }

    function setPlayerStatus(playerId, status) {

        const id = Number(playerId);

        if (!Number.isInteger(id) || id <= 0) {
            return;
        }

        if (![
            "ALIVE",
            "DIED",
            "REVEALED_LIAR"
        ].includes(status)) {
            return;
        }

        addPlayer(id);

        playerStatuses.set(id, status);

        renderPlayers();
        updateInputs();
    }

    function renderPlayers() {

        const list = element("player-list");

        list.replaceChildren();

        const ids = Array.from(knownPlayers.keys());

        ids.sort((a, b) => a - b);

        // 참가자가 6명 이상이면 2열
        list.classList.toggle("two-columns", ids.length > 5);

        for (const id of ids) {

            const item = document.createElement("li");
            const name = document.createElement("span");
            const statusText = document.createElement("span");

            const status = getStatus(id);

            name.textContent =
                "Player" + id
                + (id === myPlayerId ? " (나)" : "");

            statusText.className = "player-status";

            statusText.textContent =
                getStatusLabel(status);

            item.classList.toggle(
                "current",
                id === currentPlayerId && status === "ALIVE"
            );

            item.classList.toggle(
                "died",
                status === "DIED"
            );

            item.classList.toggle(
                "revealed",
                status === "REVEALED_LIAR"
            );

            item.append(name, statusText);

            list.appendChild(item);
        }

        element("my-status").textContent =
            getStatusLabel(getStatus(myPlayerId));
    }


    // ==================== 타이머 ====================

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
            Math.ceil(
                (clockDeadline - performance.now()) / 1000
            )
        );
    }

    function clockHasTime() {

        return clockDeadline !== null
            && remainingSeconds() > 0;
    }

    function startClock(seconds) {

        stopClock();

        const duration = Number(seconds);

        if (!Number.isFinite(duration) || duration <= 0) {

            updateInputs();

            return;
        }

        clockDeadline =
            performance.now() + duration * 1000;

        function updateClock() {

            const remaining = remainingSeconds();

            element("remaining-time").textContent =
                remaining;

            updateInputs();

            if (remaining === 0 && clockInterval !== null) {

                clearInterval(clockInterval);

                clockInterval = null;
            }
        }

        clockInterval = setInterval(updateClock, 200);

        updateClock();
    }


    // ==================== 입력 제한 ====================

    function updateInputs() {

        const connected =
            roomReady && socketPlayerId !== null;

        const canChat =
            connected &&
            phase === "CHATTING" &&
            isAlive() &&
            currentPlayerId === myPlayerId &&
            !chatPending &&
            clockHasTime();

        element("chat-input").disabled = !canChat;
        element("chat-send").disabled = !canChat;

        if (getStatus(myPlayerId) === "DIED") {

            element("chat-input").placeholder =
                "탈락하여 관전 중입니다.";

        } else if (
            getStatus(myPlayerId) === "REVEALED_LIAR"
        ) {

            element("chat-input").placeholder =
                "라이어가 발각되었습니다.";

        } else {

            element("chat-input").placeholder =
                "본인 차례에 입력해주세요";
        }

        const canVote =
            connected &&
            phase === "VOTING" &&
            isAlive() &&
            voteCandidateIds.includes(myPlayerId) &&
            !votePending &&
            !hasVoted &&
            clockHasTime();

        let selectedCandidate = false;

        const radios = document.querySelectorAll(
            'input[name="vote-target"]'
        );

        for (const radio of radios) {

            const id = Number(radio.value);

            radio.disabled =
                !canVote ||
                id === myPlayerId ||
                !knownPlayers.has(id) ||
                getStatus(id) !== "ALIVE";

            if (radio.checked && !radio.disabled) {
                selectedCandidate = true;
            }

            radio.parentElement.classList.toggle(
                "disabled",
                radio.disabled
            );
        }

        element("vote-submit").disabled =
            !canVote || !selectedCandidate;

        const canGuess =
            connected &&
            phase === "LIAR_GUESSING" &&
            getStatus(myPlayerId) !== "DIED" &&
            guessingLiarIds.includes(myPlayerId) &&
            !guessPending &&
            !hasGuessed &&
            clockHasTime();

        element("guess-input").disabled = !canGuess;
        element("guess-submit").disabled = !canGuess;

        if (phase === "LIAR_GUESSING") {

            element("guess-form").hidden =
                !guessingLiarIds.includes(myPlayerId)
                || getStatus(myPlayerId) === "DIED";
        }

        const canChooseResult =
            connected &&
            phase === "RESULT" &&
            resultChoiceReady &&
            !resultChoicePending;

        element("replay-button").disabled =
            !canChooseResult;

        element("leave-button").disabled =
            !canChooseResult;
    }


    // ==================== 채팅창 ====================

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

        if (!message) {
            return;
        }

        const entry = document.createElement("p");

        entry.className = "chat-entry system";

        entry.textContent = "[시스템] " + message;

        const log = element("chat-log");

        log.appendChild(entry);

        log.scrollTop = log.scrollHeight;
    }


    // ==================== 게임 단계 ====================

    function setPhase(nextPhase) {

        const previousPhase = phase;

        phase = nextPhase;

        if (previousPhase !== nextPhase) {
            stopClock();
        }

        switch (phase) {

            case "WAITING":

                currentPlayerId = null;

                if (
                    previousPhase === "RESULT" &&
                    roomId !== null
                ) {

                    movePage(
                        "/waitingRoom.html?roomId="
                        + encodeURIComponent(roomId)
                    );

                    return;
                }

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
                    "투표 시간입니다.";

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

                element("turn-message").textContent =
                    "게임 종료";

                break;
        }

        renderPlayers();
        updateInputs();
    }


    // ==================== 투표 화면 ====================

    function renderVoteCandidates(candidateIds) {

        const container = element("vote-candidates");

        container.replaceChildren();

        voteCandidateIds = candidateIds
            .map(Number)
            .filter(id => Number.isInteger(id) && id > 0);

        for (const id of voteCandidateIds) {

            addPlayer(id);

            const label = document.createElement("label");

            label.className = "vote-option";

            const radio = document.createElement("input");

            radio.type = "radio";
            radio.name = "vote-target";
            radio.value = String(id);
            radio.disabled = true;

            radio.addEventListener("change", updateInputs);

            const text = document.createElement("span");

            text.textContent =
                "Player" + id
                + (id === myPlayerId ? " (나)" : "");

            label.append(radio, text);

            container.appendChild(label);
        }

        if (!isAlive() ||
            !voteCandidateIds.includes(myPlayerId)) {

            element("vote-status").textContent =
                "관전 중입니다. 투표 결과를 기다려주세요.";

        } else {

            element("vote-status").textContent =
                "자기 자신에게는 투표할 수 없습니다.";
        }

        renderPlayers();
        updateInputs();
    }


    // ==================== 역할 배정 ====================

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

        resultChoiceReady = false;
        resultChoicePending = false;

        voteCandidateIds = [];
        guessingLiarIds = [];

        playerStatuses.clear();

        element("chat-log").replaceChildren();
        element("vote-candidates").replaceChildren();

        element("chat-input").value = "";
        element("guess-input").value = "";

        element("vote-status").textContent = "";
        element("guess-status").textContent = "";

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

        element("game-events").replaceChildren();

        showScreen("waiting-screen");

        renderPlayers();
        updateInputs();
    }


    // ==================== 오류 처리 ====================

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

        if (phase === "RESULT" && resultChoicePending) {

            resultChoicePending = false;

            element("result-action-note").textContent =
                message + " 다시 선택해주세요.";
        }

        showNotice(message, true);

        updateInputs();
    }


    // ==================== 방 정보 확인 ====================

    function acceptRoomMessage(message) {

        if (
            message.roomId === null ||
            message.roomId === undefined
        ) {
            return true;
        }

        const id = Number(message.roomId);

        return Number.isInteger(id) && id === roomId;
    }

    async function refreshRoom() {

        if (
            roomId === null ||
            roomLoading ||
            resultChoicePending ||
            normalNavigation
        ) {
            return;
        }

        roomLoading = true;

        try {

            const response = await fetch(
                `/rooms/${roomId}`,
                {
                    cache: "no-store",
                    credentials: "same-origin"
                }
            );

            // 이미 퇴장했거나 방이 삭제된 경우
            if (response.status === 403 ||
                response.status === 404) {

                movePage("/lobby.html");

                return;
            }

            if (!response.ok) {

                throw new Error(
                    "방 정보를 조회할 수 없습니다."
                );
            }

            const info = await response.json();

            const id = Number(info.myId);

            if (
                !Number.isInteger(id) ||
                id <= 0 ||
                !Array.isArray(info.players)
            ) {

                throw new Error(
                    "참가자 정보가 올바르지 않습니다."
                );
            }

            const ids = new Set(
                info.players.map(Number)
            );

            // 본인이 참가자 목록에 없는 경우
            if (!ids.has(id)) {

                movePage("/lobby.html");

                return;
            }

            myPlayerId = id;

            roomReady = true;

            // 퇴장한 참가자 목록에서 제거
            for (const playerId of knownPlayers.keys()) {

                if (!ids.has(playerId)) {

                    knownPlayers.delete(playerId);
                    playerStatuses.delete(playerId);
                }
            }

            // 기존 탈락 상태는 유지
            for (const playerId of ids) {

                addPlayer(playerId);
            }

            element("player-list-note").hidden = true;

            element("connection-status").textContent =
                socketPlayerId === null
                    ? "방 확인됨 · 게임 연결 대기"
                    : "게임 소켓 연결됨 · Player" + id;

            if (!gameStarted) {

                element("game-mode").textContent =
                    info.gameMode === "FOOL"
                        ? "바보 게임"
                        : "일반 라이어";
            }

            renderPlayers();
            updateInputs();

            if (!socketStarted) {

                socketStarted = true;

                LiarSocket.connect(() => {

                    if (!normalNavigation) {

                        LiarSocket.send("JOIN_GAME", roomId);
                    }
                });
            }

        } catch (error) {

            if (!resultChoicePending && !normalNavigation) {

                roomReady = false;

                element("connection-status").textContent =
                    "방 정보 확인 실패";

                showNotice(error.message, true);

                updateInputs();
            }

        } finally {

            roomLoading = false;
        }
    }


    // ==================== 서버 메시지 처리 ====================

    function handleMessage(message) {

        if (normalNavigation ||
            !acceptRoomMessage(message)) {

            return;
        }

        const data = message.data ?? {};

        switch (message.type) {

            case "CONNECTED":

                socketPlayerId = Number(data.playerId);

                refreshRoom();
                updateInputs();

                break;

            case "GAME_START":

                gameStarted = true;

                if (Array.isArray(data.playerIds)) {

                    knownPlayers.clear();

                    for (const id of data.playerIds) {

                        addPlayer(id);
                    }
                }

                element("game-mode").textContent =
                    data.gameMode === "FOOL"
                        ? "바보 게임"
                        : "일반 라이어";

                element("player-list-note").hidden = true;

                renderPlayers();

                break;

            case "PLAYER_JOIN":

                addPlayer(data.playerId);

                renderPlayers();

                refreshRoom();

                break;

            case "PLAYER_LEAVE": {

                const leftPlayerId = Number(data.playerId);

                knownPlayers.delete(leftPlayerId);
                playerStatuses.delete(leftPlayerId);

                voteCandidateIds = voteCandidateIds.filter(
                    id => id !== leftPlayerId
                );

                guessingLiarIds = guessingLiarIds.filter(
                    id => id !== leftPlayerId
                );

                if (currentPlayerId === leftPlayerId) {

                    currentPlayerId = null;
                }

                // 퇴장한 사람을 투표 후보에서도 제거
                const radios = document.querySelectorAll(
                    'input[name="vote-target"]'
                );

                for (const radio of radios) {

                    if (Number(radio.value) === leftPlayerId) {

                        radio.parentElement.remove();
                    }
                }

                renderPlayers();
                updateInputs();

                refreshRoom();

                break;
            }

            case "ROLE_INFO":

                handleRoleInfo(data);

                break;

            case "PHASE":

                setPhase(data.phase);

                break;

            case "ROUND_START":

                element("round-label").textContent =
                    data.round + " / "
                    + data.maxRound + "라운드";

                showGameEvent(data.message);

                break;

            case "TURN_START":

                setPhase("CHATTING");

                currentPlayerId = Number(data.playerId);

                chatPending = false;

                element("chat-input").value = "";

                addPlayer(currentPlayerId);

                renderPlayers();

                // 발언 순서는 채팅창에 중복 출력하지 않음
                element("turn-message").textContent =
                    data.message ?? "발언 차례입니다.";

                startClock(data.seconds);

                updateInputs();

                if (
                    currentPlayerId === myPlayerId &&
                    isAlive()
                ) {

                    element("chat-input").focus();
                }

                break;

            case "CHAT":

                addPlayer(data.playerId);

                renderPlayers();

                addChat(
                    data.playerId,
                    String(data.text ?? "")
                );

                // 본인의 정상 채팅 전송이 확인되면 오류 제거
                if (Number(data.playerId) === myPlayerId) {

                    if (element("notice").classList.contains("error")) {

                        showNotice("");
                    }

                    chatPending = false;

                    currentPlayerId = null;

                    element("chat-input").value = "";
                }

                updateInputs();

                break;

            case "VOTE_START":

                setPhase("VOTING");

                hasVoted = false;
                votePending = false;

                renderVoteCandidates(
                    Array.isArray(data.candidateIds)
                        ? data.candidateIds
                        : []
                );

                showGameEvent(data.message);

                startClock(data.seconds);

                break;

            case "VOTE_ACCEPTED":

                if (phase !== "VOTING") {
                    break;
                }

                votePending = false;

                hasVoted = true;

                element("vote-status").textContent =
                    data.message
                    ?? "투표를 완료하였습니다.";

                updateInputs();

                break;

            case "VOTE_RESULT":

                stopClock();

                currentPlayerId = null;

                votePending = false;

                hasVoted = true;

                if (data.targetId !== undefined) {

                    setPlayerStatus(
                        data.targetId,
                        data.status
                    );

                    if (
                        Number(data.targetId) === myPlayerId &&
                        data.status === "DIED"
                    ) {

                        showGameEvent(
                            "탈락하였습니다. "
                            + "게임이 끝날 때까지 관전합니다."
                        );
                    }
                }

                showGameEvent(
                    data.message ?? "투표 결과"
                );

                element("turn-message").textContent =
                    "투표 결과";

                renderPlayers();
                updateInputs();

                break;

            case "LIAR_GUESS_START":

                setPhase("LIAR_GUESSING");

                guessPending = false;
                hasGuessed = false;

                guessingLiarIds =
                    Array.isArray(data.liarIds)
                        ? data.liarIds.map(Number)
                        : [];

                for (const id of guessingLiarIds) {

                    setPlayerStatus(id, "REVEALED_LIAR");
                }

                const isGuessingLiar =
                    guessingLiarIds.includes(myPlayerId)
                    && getStatus(myPlayerId) !== "DIED";

                element("guess-form").hidden =
                    !isGuessingLiar;

                element("guess-status").textContent =
                    isGuessingLiar
                        ? "시민의 제시어를 입력해주세요."
                        : "라이어가 정답을 입력하고 있습니다.";

                element("guess-category").textContent =
                    category;

                showGameEvent(data.message);

                startClock(data.seconds);

                updateInputs();

                break;

            case "GUESS_ACCEPTED":

                if (phase !== "LIAR_GUESSING") {
                    break;
                }

                guessPending = false;
                hasGuessed = true;

                element("guess-status").textContent =
                    data.message
                    ?? "정답을 제출하였습니다.";

                updateInputs();

                break;

            case "GAME_RESULT":

                setPhase("RESULT");

                stopClock();

                resultChoiceReady = false;
                resultChoicePending = false;

                element("result-title").textContent =
                    data.winner === "LIAR"
                        ? "라이어 승리!"
                        : "시민 승리!";

                element("result-message").textContent = "";

                element("result-details").textContent =
                    "라이어: " + (data.liarIds ?? "-")
                    + " / 제시어: " + (data.keyword ?? "-");

                addNotice(data.message);

                updateInputs();

                break;

            case "REMAIN_CHOICE":

                resultChoiceReady = true;

                element("result-actions").hidden = false;
                element("result-action-note").hidden = false;

                element("result-action-note").textContent =
                    data.message
                    ?? "다시하기 또는 종료하기를 선택해주세요.";

                addNotice(data.message);

                updateInputs();

                break;

            case "LEAVE_ACCEPTED":

                resultChoiceReady = false;

                // 정상적인 종료이므로 중복 퇴장 방지
                movePage("/lobby.html");

                break;

            case "START_CANCELLED":

                // 게임 시작 직전 최소 인원 미달
                normalNavigation = true;

                clearInterval(roomRefresh);
                stopClock();

                alert(
                    data.message
                    ?? "게임 시작이 취소되었습니다."
                );

                movePage(
                    "/waitingRoom.html?roomId="
                    + encodeURIComponent(roomId)
                );

                break;

            case "NOTICE": {

                const noticeMessage =
                    String(data.message ?? "");

                if (
                    noticeMessage.startsWith("최다 득표자:") ||
                    noticeMessage === "모든 플레이어가 투표를 완료했습니다." ||
                    noticeMessage === "투표 시간 종료!" ||
                    noticeMessage === "남은 시민 수와 라이어 수가 같습니다." ||
                    noticeMessage === "정답 시간 종료!" ||
                    noticeMessage === "참가자가 퇴장하여 투표를 다시 시작합니다."
                ) {

                    showGameEvent(noticeMessage);

                } else {

                    addNotice(noticeMessage);
                }

                break;
            }

            case "ERROR":

                handleError(
                    data.message
                    ?? "요청을 처리하지 못했습니다."
                );

                break;

            case "PONG":

                break;
        }
    }


    // ==================== 채팅 요청 ====================

    element("chat-form").addEventListener(
        "submit",
        event => {

            event.preventDefault();

            if (
                element("chat-send").disabled ||
                roomId === null
            ) {
                return;
            }

            const text =
                element("chat-input").value.trim();

            if (text === "") {
                return;
            }

            chatPending = true;

            updateInputs();

            LiarSocket.send("CHAT", roomId, { text });
        }
    );


    // ==================== 투표 요청 ====================

    element("vote-form").addEventListener(
        "submit",
        event => {

            event.preventDefault();

            if (
                element("vote-submit").disabled ||
                roomId === null
            ) {
                return;
            }

            const selected = document.querySelector(
                'input[name="vote-target"]:checked'
            );

            if (selected === null || selected.disabled) {
                return;
            }

            const targetId = Number(selected.value);

            votePending = true;

            element("vote-status").textContent =
                "서버 응답을 기다립니다.";

            updateInputs();

            LiarSocket.send(
                "VOTE",
                roomId,
                { targetId }
            );
        }
    );


    // ==================== 정답 추측 요청 ====================

    element("guess-form").addEventListener(
        "submit",
        event => {

            event.preventDefault();

            if (
                element("guess-submit").disabled ||
                roomId === null
            ) {
                return;
            }

            const answer =
                element("guess-input").value.trim();

            if (answer === "") {
                return;
            }

            guessPending = true;

            element("guess-status").textContent =
                "서버 판정을 기다립니다.";

            updateInputs();

            LiarSocket.send(
                "GUESS",
                roomId,
                { answer }
            );
        }
    );


    // ==================== 다시하기 요청 ====================

    element("replay-button").addEventListener(
        "click",
        () => {

            if (
                element("replay-button").disabled ||
                roomId === null
            ) {
                return;
            }

            resultChoicePending = true;

            element("result-action-note").textContent =
                "대기실로 이동하는 중입니다.";

            updateInputs();

            LiarSocket.send("REMAIN", roomId);
        }
    );


    // ==================== 종료하기 요청 ====================

    element("leave-button").addEventListener(
        "click",
        () => {

            if (
                element("leave-button").disabled ||
                roomId === null
            ) {
                return;
            }

            resultChoicePending = true;

            element("result-action-note").textContent =
                "방에서 퇴장하는 중입니다.";

            updateInputs();

            LiarSocket.send("LEAVE", roomId);
        }
    );


    // ==================== 페이지 이탈 처리 ====================

    window.addEventListener("pagehide", () => {

        clearInterval(roomRefresh);

        stopClock();

        if (normalNavigation || roomId === null) {

            return;
        }

        // 새로고침, 뒤로가기, 브라우저 종료 시 퇴장
        const url = `/rooms/${roomId}/leave`;

        const sent = navigator.sendBeacon(url);

        if (!sent) {

            fetch(url, {
                method: "POST",
                keepalive: true
            }).catch(() => {});
        }
    });

    // 이전 게임 페이지가 복원되는 경우
    window.addEventListener("pageshow", event => {

        if (event.persisted) {

            movePage("/lobby.html");
        }
    });


    // ==================== 초기 설정 ====================

    async function initGame() {

        element("room-label").textContent =
            roomId === null
                ? "게임방"
                : roomId + "번 방";

        showScreen("waiting-screen");

        updateInputs();

        if (roomId === null) {

            showNotice(
                "방 번호가 없습니다. 로비에서 입장해주세요.",
                true
            );

            return;
        }

        const navigation =
            performance.getEntriesByType("navigation")[0];

        // 새로고침한 경우 중도 퇴장
        if (navigation?.type === "reload") {

            try {

                await fetch(`/rooms/${roomId}/leave`, {
                    method: "POST",
                    keepalive: true
                });

            } catch (error) {

                console.error(
                    "새로고침 퇴장 요청 실패:",
                    error
                );
            }

            movePage("/lobby.html");

            return;
        }

        // 뒤로가기 등으로 이전 게임 화면에 접근한 경우
        if (navigation?.type === "back_forward") {

            movePage("/lobby.html");

            return;
        }

        if (typeof LiarSocket === "undefined") {

            element("connection-status").textContent =
                "통신 코드 없음";

            showNotice(
                "socket.js를 불러오지 못했습니다.",
                true
            );

            return;
        }

        // 일반 게임 메시지 처리
        LiarSocket.on("*", handleMessage);

        // 접수 응답 처리
        LiarSocket.on("VOTE_ACCEPTED", handleMessage);

        LiarSocket.on("GUESS_ACCEPTED", handleMessage);

        refreshRoom();

        // 방 정보 주기적 갱신
        roomRefresh = setInterval(refreshRoom, 3000);
    }

    initGame();
});
