package com.liargame.controller;

import java.util.concurrent.atomic.AtomicInteger;

import jakarta.servlet.http.HttpSession;

import org.springframework.web.bind.annotation.*;

import com.liargame.model.Player;

// 로비에 입장시 자동으로 플레이어 객체가 생성되도록 함

@RestController
@RequestMapping("/players")
public class PlayerController {

    private final AtomicInteger playerCount = new AtomicInteger(0);

    @PostMapping("/connect")
    public void connect(HttpSession session) {

        if (session.getAttribute("player") == null) {

            Player player = new Player(1, false);
            session.setAttribute("player", player);

            int count = playerCount.incrementAndGet();

            System.out.println("플레이어 객체 생성 [" + count + "명]");
        }
    }
}