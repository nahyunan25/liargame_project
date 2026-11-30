"use strict";

// 투표·정답 접수 응답 처리 (D 담당)
// 화면 전환과 투표·정답 보내기는 game.js가 처리하고,
// vote.js는 game.js가 처리하지 않는 접수 응답만 처리한다.
(() => {
    const element = (id) => document.getElementById(id);

    if (typeof LiarSocket === "undefined") {
        return;
    }

    // 내 투표가 저장됐을 때 (VoteService가 보냄)
    LiarSocket.on("VOTE_ACCEPTED", (msg) => {
        const data = msg.data ?? {};
        element("vote-status").textContent =
            data.message ?? "투표를 완료하였습니다.";
    });

    // 내 정답이 접수됐을 때 (GameService가 보냄)
    LiarSocket.on("GUESS_ACCEPTED", (msg) => {
        const data = msg.data ?? {};
        element("guess-status").textContent =
            data.message ?? "정답을 제출했습니다. 판정을 기다립니다.";
    });
})();