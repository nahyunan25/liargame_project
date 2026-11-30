
// ========================================
// 전역 변수
// ========================================

let rooms = [];

let lobbyStompClient = null;
let lobbyRefreshTimer = null;

let loading = false;
let reloadPending = false;

let creating = false;
let joining = false;
let moving = false;
let playerConnected = false;


// ========================================
// 방 목록 조회
// ========================================

async function loadRooms() {

    if (moving) return;

    // 이미 조회 중이면 추가 조회 예약
    if (loading) {

        reloadPending = true;

        return;
    }

    loading = true;

    try {

        const response = await fetch("/rooms", {

            cache: "no-store"
        });

        if (!response.ok) {

            throw new Error("방 목록 조회 실패");
        }

        rooms = await response.json();

        if (!moving) {

            searchRooms();
        }

    } catch (error) {

        console.error(
            "방 목록 조회 오류:",
            error
        );

        if (!moving) {

            startLobbyPolling();
        }

    } finally {

        loading = false;

        // 조회 중 새로운 이벤트가 발생했다면 다시 조회
        if (reloadPending && !moving) {

            reloadPending = false;

            loadRooms();
        }
    }
}


// ========================================
// 방 목록 출력
// ========================================

function renderRooms(roomList) {

    const container =
        document.getElementById("roomList");

    container.replaceChildren();


    // 표시할 방이 없는 경우
    if (roomList.length === 0) {

        container.textContent =
            "현재 표시할 방이 없습니다.";

        return;
    }


    // 각 방의 정보 출력
    roomList.forEach(room => {

        const isPublic =
            room.public ?? room.isPublic;

        const div = document.createElement("div");

        div.className = "room";

        const info = document.createElement("div");


        // 방 제목
        const title = document.createElement("h3");

        title.textContent =
            (isPublic ? "🔓 " : "🔒 ") + room.title;


        // 게임 모드
        const mode =
            room.gameMode === "LIAR"
                ? "라이어게임"
                : "바보게임";


        // 난이도
        const difficulty =
            room.difficulty === "EASY"
                ? "쉬움"
                : "어려움";


        // 방 상세 정보
        const detail = document.createElement("p");

        detail.textContent =
            `방 번호: ${room.roomId} | ${mode} | ${difficulty}`;


        // 현재 인원수
        const count = document.createElement("p");

        count.textContent =
            `${room.currentPlayers}/${room.maxPlayers}명`;


        // 방 상태
        const state = document.createElement("p");

        state.textContent =
            room.state === "WAITING"
                ? "대기 중"
                : "게임 중";


        // 입장 버튼
        const button = document.createElement("button");

        button.textContent = "입장";

        button.disabled =
            !playerConnected ||
            moving ||
            creating ||
            joining ||
            room.state !== "WAITING" ||
            room.currentPlayers >= room.maxPlayers;

        button.onclick = () => joinRoom(room);


        // 화면에 추가
        info.append(
            title,
            detail,
            count,
            state
        );

        div.append(info, button);

        container.appendChild(div);
    });
}


// ========================================
// 방 검색
// ========================================

function searchRooms() {

    const keyword = document.getElementById("searchInput")
        .value
        .replace(/\s+/g, "")
        .toLowerCase();

    const filteredRooms = rooms.filter(room =>

        room.title
            .replace(/\s+/g, "")
            .toLowerCase()
            .includes(keyword)
    );

    renderRooms(filteredRooms);
}


// ========================================
// 방 생성 창 열기
// ========================================

function openCreateRoom() {

    if (!playerConnected) {

        alert("플레이어 접속이 완료되지 않았습니다.");

        return;
    }

    if (moving || creating || joining) {

        return;
    }

    document.getElementById("createRoomDialog")
        .showModal();
}


// ========================================
// 방 생성 창 닫기
// ========================================

function closeCreateRoom() {

    document.getElementById("createRoomDialog")
        .close();
}


// ========================================
// 공개방 / 비공개방 선택
// ========================================

function togglePassword() {

    const isPublic =
        document.getElementById("isPublic").value === "true";

    document.getElementById("passwordArea").hidden =
        isPublic;

    if (isPublic) {

        document.getElementById("password").value = "";
    }
}


// ========================================
// 방 생성
// ========================================

async function createRoom() {

    if (!playerConnected ||
        moving ||
        creating ||
        joining) {

        return;
    }


    // 입력값 가져오기
    const title =
        document.getElementById("roomTitle")
            .value.trim();

    const gameMode =
        document.getElementById("gameMode").value;

    const difficulty =
        document.getElementById("difficulty").value;

    const maxPlayers =
        Number(
            document.getElementById("maxPlayers").value
        );

    const isPublic =
        document.getElementById("isPublic").value === "true";

    const password =
        isPublic
            ? null
            : document.getElementById("password").value;


    // ================= 입력값 검사 =================

    if (!title) {

        alert("방 제목을 입력하세요.");

        return;
    }

    if (title.length > 100) {

        alert("방 제목은 100자 이하로 입력하세요.");

        return;
    }

    if (!Number.isInteger(maxPlayers) ||
        maxPlayers < 3 ||
        maxPlayers > 10) {

        alert("최대 인원은 3~10명으로 설정하세요.");

        return;
    }

    if (!isPublic &&
        (!password || !password.trim())) {

        alert("비밀번호를 입력하세요.");

        return;
    }


    // ================= 요청 DTO 생성 =================

    const dto = {

        title: title,

        gameMode: gameMode,

        difficulty: difficulty,

        maxPlayers: maxPlayers,

        public: isPublic,

        password: password
    };


    creating = true;

    document.getElementById("createRoomButton")
        .disabled = true;

    searchRooms();


    try {

        // 방 생성 요청
        const response = await fetch("/rooms", {

            method: "POST",

            headers: {

                "Content-Type": "application/json"
            },

            body: JSON.stringify(dto)
        });

        if (!response.ok) {

            throw new Error("방 생성 실패");
        }

        const roomId = await response.json();

        closeCreateRoom();

        // 생성한 방의 대기실로 이동
        await moveToWaitingRoom(roomId);

    } catch (error) {

        alert(error.message);

    } finally {

        creating = false;

        document.getElementById("createRoomButton")
            .disabled = false;

        if (!moving) {

            searchRooms();
        }
    }
}


// ========================================
// 기존 방 입장
// ========================================

async function joinRoom(room) {

    if (!playerConnected ||
        moving ||
        creating ||
        joining) {

        return;
    }

    if (room.state !== "WAITING") {

        alert("이미 게임이 시작된 방입니다.");

        return;
    }

    if (room.currentPlayers >= room.maxPlayers) {

        alert("방의 정원이 가득 찼습니다.");

        return;
    }

    const isPublic =
        room.public ?? room.isPublic;

    let password = null;


    // 비공개방 비밀번호 입력
    if (!isPublic) {

        password = prompt(
            "방 비밀번호를 입력하세요."
        );

        if (password === null) {

            return;
        }
    }


    // 요청 DTO 생성
    const dto = {

        roomId: room.roomId,

        password: password
    };


    joining = true;

    searchRooms();


    try {

        const response = await fetch("/rooms/join", {

            method: "POST",

            headers: {

                "Content-Type": "application/json"
            },

            body: JSON.stringify(dto)
        });

        if (!response.ok) {

            throw new Error("입장 요청 실패");
        }

        const success = await response.json();

        if (success) {

            // 입장한 방의 대기실로 이동
            await moveToWaitingRoom(room.roomId);

        } else {

            alert(
                "방에 입장할 수 없습니다. " +
                "비밀번호 또는 방 상태를 확인하세요."
            );

            loadRooms();
        }

    } catch (error) {

        alert(error.message);

    } finally {

        joining = false;

        if (!moving) {

            searchRooms();
        }
    }
}


// ========================================
// 대기실 이동
// ========================================

async function moveToWaitingRoom(roomId) {

    moving = true;

    stopLobbyPolling();


    // 로비 WebSocket 연결 종료
    try {

        if (lobbyStompClient) {

            await lobbyStompClient.deactivate();
        }

    } catch (error) {

        console.error(
            "로비 WebSocket 종료 오류:",
            error
        );
    }


    // 대기실로 이동
    window.location.href =
        `/waitingRoom.html?roomId=${roomId}`;
}


// ========================================
// 로비 연결 상태 표시
// ========================================

function setLobbyStatus(text, connected = false) {

    const status =
        document.getElementById("lobbyStatus");

    status.textContent = text;

    status.style.color =
        connected ? "#86efac" : "#facc15";
}


// ========================================
// 임시 Polling 시작
// ========================================

function startLobbyPolling() {

    if (!playerConnected ||
        moving ||
        lobbyRefreshTimer !== null) {

        return;
    }

    // WebSocket 연결 실패 시 3초마다 방 목록 조회
    lobbyRefreshTimer =
        setInterval(loadRooms, 3000);

    console.log("로비 Polling 시작");
}


// ========================================
// Polling 중단
// ========================================

function stopLobbyPolling() {

    if (lobbyRefreshTimer !== null) {

        clearInterval(lobbyRefreshTimer);

        lobbyRefreshTimer = null;

        console.log("로비 Polling 중단");
    }
}


// ========================================
// 로비 WebSocket 연결
// ========================================

function connectLobbyWebSocket() {

    if (moving || lobbyStompClient?.active) {

        return;
    }


    // STOMP 라이브러리 로딩 확인
    if (typeof StompJs === "undefined") {

        setLobbyStatus(
            "실시간 연결 실패 · 임시 갱신 중"
        );

        startLobbyPolling();

        return;
    }


    const protocol =
        window.location.protocol === "https:"
            ? "wss:"
            : "ws:";


    lobbyStompClient = new StompJs.Client({

        brokerURL:
            `${protocol}//${window.location.host}/ws`,

        reconnectDelay: 3000,

        connectionTimeout: 5000,

        heartbeatIncoming: 10000,

        heartbeatOutgoing: 10000,


        // ================= WebSocket 연결 성공 =================

        onConnect: () => {

            if (moving) return;

            console.log("로비 WebSocket 연결 완료");

            setLobbyStatus(
                "● 연결됨",
                true
            );


            // 로비 변경 이벤트 구독
            lobbyStompClient.subscribe(

                "/topic/lobby",

                frame => {

                    if (moving) return;

                    try {

                        const dto = JSON.parse(frame.body);

                        handleLobbyEvent(dto);

                    } catch (error) {

                        console.error(
                            "로비 이벤트 처리 오류:",
                            error
                        );
                    }
                }
            );


            // WebSocket 연결 성공 시 Polling 중단
            stopLobbyPolling();


            // 연결 또는 재연결 후 최신 방 목록 조회
            loadRooms();
        },


        // ================= STOMP 오류 =================

        onStompError: frame => {

            if (moving) return;

            console.error(
                "로비 STOMP 오류:",
                frame
            );

            setLobbyStatus(
                "서버 연결 오류 · 임시 갱신 중"
            );

            startLobbyPolling();
        },


        // ================= WebSocket 오류 =================

        onWebSocketError: error => {

            if (moving) return;

            console.error(
                "로비 WebSocket 오류:",
                error
            );

            setLobbyStatus(
                "연결 오류 · 임시 갱신 중"
            );

            startLobbyPolling();
        },


        // ================= WebSocket 연결 종료 =================

        onWebSocketClose: () => {

            console.log("로비 WebSocket 연결 종료");

            // 대기실 이동을 위한 정상 종료라면 무시
            if (moving) return;

            setLobbyStatus(
                "서버 재연결 중..."
            );

            startLobbyPolling();
        }
    });

    lobbyStompClient.activate();
}


// ========================================
// 로비 변경 이벤트 처리
// ========================================

function handleLobbyEvent(dto) {

    if (moving || !dto) {

        return;
    }

    console.log(
        "로비 이벤트 수신:",
        dto
    );

    switch (dto.type) {

        case "LOBBY_UPDATE":

            // 방 목록에 변경 사항이 발생한 경우
            loadRooms();

            break;

        default:

            console.log(
                "알 수 없는 로비 이벤트:",
                dto.type
            );
    }
}


// ========================================
// 로비 최초 접속
// ========================================

async function init() {

    try {

        setLobbyStatus("플레이어 접속 중...");


        // 1. Player 객체 자동 생성 및 세션 등록
        const response = await fetch(
            "/players/connect",
            {
                method: "POST"
            }
        );

        if (!response.ok) {

            throw new Error("플레이어 접속 실패");
        }

        playerConnected = true;


        // 2. 최초 방 목록 조회
        await loadRooms();


        // 3. WebSocket 연결 전까지 임시 Polling
        startLobbyPolling();


        // 4. 로비 WebSocket 연결
        connectLobbyWebSocket();

    } catch (error) {

        setLobbyStatus("플레이어 접속 실패");

        alert(error.message);
    }
}


// ========================================
// 최초 실행
// ========================================

init();
