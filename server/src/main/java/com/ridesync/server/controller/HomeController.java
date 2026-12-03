package com.ridesync.server.controller;

import com.ridesync.server.dto.HomeResponse;
import com.ridesync.server.service.HomeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class HomeController {
    private final HomeService home;

    @GetMapping("/api/v1/users/me/home")
    public HomeResponse getHome(@AuthenticationPrincipal Long userId) {
        return home.getHome(userId);
    }
}
