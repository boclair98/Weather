package com.example.WebSideProject.controller;

import com.example.WebSideProject.config.SecurityHeadersFilter;
import com.example.WebSideProject.service.WeatherSafetyService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.util.UriComponentsBuilder;

@Controller
public class HomeController {

    private static final String LOGIN_URL = "https://mcp.coders.kr/sso/login";
    private static final String LOGOUT_URL = "https://mcp.coders.kr/sso/logout";

    private final String appBaseUrl;
    private final WeatherSafetyService safety;

    public HomeController(@Value("${app.base-url:http://localhost:8080}") String appBaseUrl,
                          WeatherSafetyService safety) {
        this.safety = safety;
        this.appBaseUrl = appBaseUrl.replaceAll("/+$", "");
    }

    @GetMapping("/")
    public String home(
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId,
            HttpServletRequest request,
            Model model
    ) {
        if ("GET".equals(request.getMethod())) safety.prefetchBulletins();
        boolean signedIn = codersUserId != null && !codersUserId.isBlank();
        String returnUrl = appBaseUrl + "/";
        model.addAttribute("codersPlatform", true);
        model.addAttribute("signedIn", signedIn);
        model.addAttribute("loginUrl", buildPlatformUrl(LOGIN_URL, returnUrl));
        model.addAttribute("logoutUrl", buildPlatformUrl(LOGOUT_URL, returnUrl));
        model.addAttribute("cspNonce", request.getAttribute(SecurityHeadersFilter.CSP_NONCE_ATTRIBUTE));
        return "index";
    }

    private String buildPlatformUrl(String baseUrl, String returnUrl) {
        return UriComponentsBuilder.fromUriString(baseUrl)
                .queryParam("return_to", returnUrl)
                .build()
                .encode()
                .toUriString();
    }
}
