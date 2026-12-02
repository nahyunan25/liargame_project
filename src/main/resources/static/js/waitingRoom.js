
// ========================================
// 전역 변수
// ========================================

const params = new URLSearchParams(window.location.search);
const roomId = params.get("roomId");

let room = null;
let stompClient = null;
let refreshTimer = null;

let leaving = false;
let loading = false;
let starting = false;
let reloadPending = false;


// ========================================
// 방 정보 조회
// ========================================

async function loadRoom() {

    if (leaving) return;

    if (loading) {
        reloadPending = true;
        return;
    }

    loading = true;

    try {

        const response = await fetch(
            `/rooms/${roomId}`,
            {
                cache: "no-store"
            }
        );

        if ([502, 503, 504].includes(response.status)) {
            startPolling();
            return;
        }

        if (!response.ok) {
            throw new Error("방 정보를 조회할 수 없습니다.");
        }

        room = await response.json();

        if (leaving) return;

        // 게임 시작 이벤트를 놓친 경우에도 이동
        if (room.state === "PLAYING") {
            moveToGame();
            return;
        }

        renderRoom();

    } catch (error) {

        console.error("방 정보 조회 오류:", error);

        // 일시적인 네트워크 오류
        if (error instanceof TypeError) {
            startPolling();
            return;
        }

        leaving = true;

        stopPolling();

        if (stompClient) {
            stompClient.deactivate();
        }

        alert(error.message);

        window.location.replace("/lobby.html");

    } finally {

        loading = false;

        if (reloadPending && !leaving) {

            reloadPending = false;

            loadRoom();
        }
    }
}


// ========================================
// 방 정보 출력
// ========================================

function renderRoom() {

    if (!room) return;

    document.getElementById("roomTitle").textContent =
        room.title;

    const mode =
        room.gameMode === "LIAR"
            ? "라이어게임"
            : "바보게임";

    const difficulty =
        room.difficulty === "EASY"
            ? "쉬움"
            : "어려움";

    const isPublic =
        room.isPublic ?? room.public;

    const visibility =
        isPublic ? "공개방" : "비공개방";

    document.getElementById("roomDetail").textContent =
        `방 번호: ${room.roomId} | ${mode} | ${difficulty} | ${visibility}`;
		
	if(!isPublic){
		document.getElementById("roomDetail").textContent +=
			`| 비밀번호: ${room.password}`;
	}

    document.getElementById("roomState").textContent =
        room.state === "WAITING"
            ? "대기 중"
            : "게임 중";

    document.getElementById("playerCount").textContent =
        `${room.currentPlayers}/${room.maxPlayers}명`;

    renderPlayers();

    updateStartButton();

    setChatEnabled(
        stompClient?.connected &&
        room.state === "WAITING"
    );
}


// ========================================
// 참가자 목록 출력
// ========================================

function renderPlayers() {

    const container =
        document.getElementById("playerList");

    container.replaceChildren();

    room.players.forEach(playerId => {

        const card = document.createElement("div");

        card.className = "player-card";

        const isHost =
            Number(playerId) === Number(room.hostId);

        const isMe =
            Number(playerId) === Number(room.myId);

        // 방장 표시
        if (isHost) {
            card.classList.add("host");
        }

        // 본인에게만 노란색 테두리
        if (isMe) {
            card.classList.add("me");
        }

        const icon = document.createElement("div");

        icon.className = "player-icon";
        icon.textContent = "👤";

        const name = document.createElement("div");

        name.className = "player-name";
        name.textContent = `Player ${playerId}`;

        const role = document.createElement("div");

        role.className = "player-role";

        role.textContent =
            isHost ? "♛ 방장" : "참가자";

        // 본인 표시
        if (isMe) {
            role.textContent += " (나)";
        }

        card.append(icon, name, role);

        container.appendChild(card);
    });


    // 남은 빈자리 표시

    const emptyCount =
        room.maxPlayers - room.players.length;

    for (let i = 0; i < emptyCount; i++) {

        const card = document.createElement("div");

        card.className = "player-card empty";

        card.innerHTML = `
            <div class="player-icon">＋</div>
            <div class="player-name">빈자리</div>
            <div class="player-role">입장 가능</div>
        `;

        container.appendChild(card);
    }
}


// ========================================
// 게임 시작 버튼 상태
// ========================================

function updateStartButton() {

    const button =
        document.getElementById("startButton");

    const message =
        document.getElementById("startMessage");

    button.disabled =
        !room ||
        !room.isHost ||
        !room.canStart ||
        room.state !== "WAITING" ||
        leaving ||
        starting;

    if (!room) {

        message.textContent = "";

    } else if (starting) {

        message.textContent = "게임 시작 중...";

    } else if (!room.isHost) {

        message.textContent =
            "방장만 게임을 시작할 수 있습니다.";

    } else if (room.currentPlayers < 3) {

        message.textContent =
            "최소 3명의 참가자가 필요합니다.";

    } else if (!room.canStart) {

        message.textContent =
            "아직 게임을 시작할 수 없습니다.";

    } else {

        message.textContent =
            "게임을 시작할 수 있습니다.";
    }
}


// ========================================
// 임시 Polling 시작
// ========================================

function startPolling() {

    if (refreshTimer !== null || leaving) {
        return;
    }

    refreshTimer = setInterval(loadRoom, 3000);

    console.log("대기실 Polling 시작");
}


// ========================================
// Polling 중단
// ========================================

function stopPolling() {

    if (refreshTimer !== null) {

        clearInterval(refreshTimer);

        refreshTimer = null;

        console.log("대기실 Polling 중단");
    }
}


// ========================================
// 방 나가기
// ========================================

async function leaveRoom() {

    if (leaving || starting) {
        return;
    }

    if (!confirm("정말 방을 나가시겠습니까?")) {
        return;
    }

    leaving = true;

    stopPolling();

    setChatEnabled(false);

    updateStartButton();

    try {

        // 서버에 실제 퇴장 요청
        const response = await fetch(
            `/rooms/${roomId}/leave`,
            {
                method: "POST"
            }
        );

        if (!response.ok) {
            throw new Error("방 나가기 실패");
        }

    } catch (error) {

        leaving = false;

        alert(error.message);

        if (!stompClient?.connected) {
            startPolling();
        }

        loadRoom();

        return;
    }


    // WebSocket 연결 종료
    try {

        if (stompClient) {
            await stompClient.deactivate();
        }

    } catch (error) {

        console.error("WebSocket 종료 오류:", error);
    }


    // 로비 이동
    window.location.replace("/lobby.html");
}


// ========================================
// 게임 시작 요청
// ========================================

async function startGame() {

    if (!room ||
        !room.isHost ||
        !room.canStart ||
        leaving ||
        starting) {

        return;
    }

    starting = true;

    updateStartButton();

    try {

        const response = await fetch(
            `/rooms/${roomId}/start`,
            {
                method: "POST"
            }
        );

        if (!response.ok) {
            throw new Error("게임 시작 요청 실패");
        }

        const success = await response.json();

        if (!success) {

            alert("게임을 시작할 수 없습니다.");

        } else {

            // 방장도 게임 화면으로 이동
            moveToGame();
        }

    } catch (error) {

        alert(error.message);

    } finally {

        starting = false;

        if (!leaving) {

            updateStartButton();

            loadRoom();
        }
    }
}


// ========================================
// 게임 화면 이동
// ========================================

async function moveToGame() {

    if (leaving) return;

    leaving = true;

    stopPolling();

    setChatEnabled(false);

    try {

        if (stompClient) {
            await stompClient.deactivate();
        }

    } catch (error) {

        console.error("WebSocket 종료 오류:", error);
    }

    // 방 퇴장 없이 게임 화면으로 이동
    window.location.replace(
        `/game.html?roomId=${roomId}`
    );
}


// ========================================
// 채팅 입력 활성화 및 비활성화
// ========================================

function setChatEnabled(enabled) {

    document.getElementById("chatInput").disabled =
        !enabled;

    document.getElementById("sendButton").disabled =
        !enabled;
}


// ========================================
// 채팅 연결 상태 표시
// ========================================

function setChatStatus(text, connected = false) {

    const status =
        document.getElementById("chatStatus");

    status.textContent = text;

    status.style.color =
        connected ? "#86efac" : "#facc15";
}


// ========================================
// WebSocket 연결
// ========================================

function connectWebSocket() {

    if (leaving || stompClient?.active) {
        return;
    }

    // STOMP 라이브러리 확인

    if (typeof StompJs === "undefined") {

        setChatStatus("실시간 연결 실패");

        startPolling();

        return;
    }

    const protocol =
        window.location.protocol === "https:"
            ? "wss:"
            : "ws:";

    stompClient = new StompJs.Client({

        brokerURL:
            `${protocol}//${window.location.host}/ws-stomp`,

        reconnectDelay: 3000,

        connectionTimeout: 5000,

        heartbeatIncoming: 10000,

        heartbeatOutgoing: 10000,


        // WebSocket 연결 성공

        onConnect: () => {

            if (leaving) return;

            console.log("대기실 WebSocket 연결 완료");

            setChatStatus("● 연결됨", true);


            // 채팅 메시지 구독

            stompClient.subscribe(

                `/topic/rooms/${roomId}/chat`,

                frame => {

                    if (leaving) return;

                    try {

                        const dto = JSON.parse(frame.body);

                        renderChat(dto);

                    } catch (error) {

                        console.error(
                            "채팅 메시지 처리 오류:",
                            error
                        );
                    }
                }
            );


            // 대기실 이벤트 구독

            stompClient.subscribe(

                `/topic/rooms/${roomId}/events`,

                frame => {

                    if (leaving) return;

                    try {

                        const dto = JSON.parse(frame.body);

                        handleRoomEvent(dto);

                    } catch (error) {

                        console.error(
                            "대기실 이벤트 처리 오류:",
                            error
                        );
                    }
                }
            );


            // 연결 성공 시 Polling 중단

            stopPolling();

            setChatEnabled(
                room?.state === "WAITING"
            );

            loadRoom();
        },


        // STOMP 오류

        onStompError: frame => {

            if (leaving) return;

            console.error("STOMP 오류:", frame);

            setChatStatus("서버 연결 오류");

            setChatEnabled(false);

            startPolling();
        },


        // WebSocket 오류

        onWebSocketError: error => {

            if (leaving) return;

            console.error("WebSocket 오류:", error);

            setChatStatus("연결 오류");

            setChatEnabled(false);

            startPolling();
        },


        // WebSocket 연결 종료

        onWebSocketClose: () => {

            if (leaving) return;

            console.log("대기실 WebSocket 연결 종료");

            setChatStatus("재연결 중...");

            setChatEnabled(false);

            startPolling();
        }
    });

    stompClient.activate();
}


// ========================================
// 채팅 메시지 전송
// ========================================

function sendChat() {

    if (leaving ||
        !stompClient?.connected ||
        room?.state !== "WAITING") {

        return;
    }

    const input =
        document.getElementById("chatInput");

    const message = input.value.trim();

    if (!message) return;

    if (message.length > 500) {

        alert("메시지는 500자 이하로 입력하세요.");

        return;
    }

    stompClient.publish({

        destination:
            `/app/rooms/${roomId}/chat`,

        headers: {
            "content-type": "application/json"
        },

        body: JSON.stringify({

            type: "CHAT",

            roomId: Number(roomId),

            data: {
                text: message
            }
        })
    });

    input.value = "";

    input.focus();
}


// ========================================
// 채팅 메시지 출력
// ========================================

function renderChat(dto) {

    if (!dto ||
        dto.type !== "CHAT" ||
        Number(dto.roomId) !== Number(roomId) ||
        !dto.data) {

        return;
    }

    const container =
        document.getElementById("chatMessages");

    const message = document.createElement("div");

    message.className = "chat-message";

    const playerId = dto.data.playerId;

    const isMe =
        Number(playerId) === Number(room?.myId);

    if (isMe) {
        message.classList.add("my-message");
    }

    const sender = document.createElement("div");

    sender.className = "chat-sender";

    sender.textContent =
        `Player ${playerId}${isMe ? " (나)" : ""}`;

    const text = document.createElement("div");

    text.className = "chat-text";

    text.textContent = dto.data.text;

    message.append(sender, text);

    container.appendChild(message);

    container.scrollTop = container.scrollHeight;
}


// ========================================
// 시스템 메시지 출력
// ========================================

function renderSystemMessage(text, type = "") {

    const container =
        document.getElementById("chatMessages");

    const message = document.createElement("div");

    message.className = "system-message";

    if (type === "HOST_CHANGE") {
        message.classList.add("host-change");
    }

    message.textContent = text;

    container.appendChild(message);

    container.scrollTop = container.scrollHeight;
}


// ========================================
// 대기실 이벤트 처리
// ========================================

function handleRoomEvent(dto) {

    if (leaving ||
        !dto ||
        Number(dto.roomId) !== Number(roomId)) {

        return;
    }

    console.log("대기실 이벤트 수신:", dto);

    switch (dto.type) {


        // 새로운 참가자 입장

        case "PLAYER_JOIN":

            renderSystemMessage(
                `Player ${dto.data.playerId}님이 입장했습니다.`
            );

            loadRoom();

            break;


        // 참가자 퇴장

        case "PLAYER_LEAVE":

            renderSystemMessage(
                `Player ${dto.data.playerId}님이 퇴장했습니다.`
            );

            loadRoom();

            break;


        // 방장 변경

        case "HOST_CHANGE":

            renderSystemMessage(
                `Player ${dto.data.hostId}님이 방장이 되었습니다.`,
                "HOST_CHANGE"
            );

            loadRoom();

            break;


        // 게임 시작

        case "GAME_START":

            moveToGame();

            break;


        // 방 정보 변경

        case "ROOM_UPDATE":

            loadRoom();

            break;


        // 게임 종료

        case "GAME_END":

            loadRoom();

            break;


        default:

            console.log(
                "알 수 없는 이벤트:",
                dto.type
            );
    }
}


// ========================================
// 브라우저 뒤로가기 처리
// ========================================

function setupBackNavigation() {

    // 현재 페이지를 방문 기록에 추가

    history.pushState(
        null,
        "",
        window.location.href
    );

    window.addEventListener("popstate", () => {

        // 현재 대기실 화면 유지

        history.pushState(
            null,
            "",
            window.location.href
        );

        if (leaving) return;

        // 기존 방 나가기 함수 재사용

        leaveRoom();
    });
}


// ========================================
// Enter 키로 채팅 전송
// ========================================

document.getElementById("chatInput")
    .addEventListener("keydown", event => {

        if (event.key === "Enter" &&
            !event.isComposing) {

            event.preventDefault();

            sendChat();
        }
    });


// ========================================
// 대기실 최초 접속
// ========================================

async function initWaitingRoom() {

    if (!roomId ||
        !/^[1-9]\d*$/.test(roomId)) {

        alert("잘못된 방 번호입니다.");

        window.location.replace("/lobby.html");

        return;
    }

    setupBackNavigation();

    setChatEnabled(false);

    await loadRoom();

    if (leaving) return;

    startPolling();

    connectWebSocket();
}


// ========================================
// 최초 실행
// ========================================

initWaitingRoom();