package com.example.WebSideProject.controller;

import com.example.WebSideProject.dto.UserDto;
import com.example.WebSideProject.service.EmailVerificationService;
import com.example.WebSideProject.service.ProductFunnelMetrics;
import com.example.WebSideProject.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final EmailVerificationService emailVerificationService;
    private final ProductFunnelMetrics productFunnelMetrics;

    @Value("${app.base-url:http://localhost:8080}")
    private String appBaseUrl;

    @PostMapping("/email-verification/request")
    public ResponseEntity<EmailVerificationService.VerificationResponse> requestEmailVerification(
            @Valid @RequestBody UserDto.EmailVerificationRequest request,
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        EmailVerificationService.VerificationResponse response = emailVerificationService
                .requestVerification(codersUserId, request.getEmail());
        productFunnelMetrics.record("verification_requested");
        return ResponseEntity.accepted().body(response);
    }

    @PostMapping("/email-verification/confirm")
    public ResponseEntity<EmailVerificationService.VerificationResponse> confirmEmailVerificationCode(
            @Valid @RequestBody UserDto.EmailVerificationConfirmRequest request,
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        EmailVerificationService.VerificationResponse response = emailVerificationService
                .confirmCode(codersUserId, request.getEmail(), request.getCode());
        productFunnelMetrics.record("verification_confirmed");
        return ResponseEntity.ok(response);
    }

    /**
     * Kept temporarily so links from an older email do not result in a blank
     * page. New verification emails never contain a link; they use a code.
     */
    @Deprecated
    @GetMapping("/email-verification/confirm")
    public ResponseEntity<Void> confirmEmailVerification(@RequestParam String token) {
        emailVerificationService.confirm(token);
        URI location = UriComponentsBuilder
                .fromUriString(appBaseUrl.replaceAll("/+$", ""))
                .queryParam("emailVerified", token)
                .build()
                .encode()
                .toUri();
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(location)
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @PostMapping("/subscribe")
    public ResponseEntity<?> subscribe(
            @Valid @RequestBody UserDto.RegisterRequest request,
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        List<UserDto.Response> responses = userService.registerAll(request, codersUserId);
        productFunnelMetrics.record("subscription_completed", request.getSubscriptionSource());
        if (responses.size() == 1) {
            return ResponseEntity.created(URI.create("/api/users/me")).body(responses.get(0));
        }
        UserDto.BatchResponse response = UserDto.BatchResponse.builder()
                .successCount(responses.size())
                .recipients(responses.stream().map(UserDto.Response::getEmail).toList())
                .message(responses.size() + "개의 이메일 구독이 완료되었습니다! 각 메일함을 확인해주세요.")
                .build();
        return ResponseEntity.created(URI.create("/api/users/me")).body(response);
    }

    @PostMapping("/unsubscribe")
    public ResponseEntity<UserDto.BatchResponse> unsubscribeByEmail(
            @Valid @RequestBody UserDto.UnsubscribeRequest request,
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        List<UserDto.Response> responses = userService.unsubscribeAll(request, codersUserId);
        UserDto.BatchResponse response = UserDto.BatchResponse.builder()
                .successCount(responses.size())
                .recipients(responses.stream().map(UserDto.Response::getEmail).toList())
                .message(responses.size() + "개의 이메일 구독이 취소되었습니다.")
                .build();
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/unsubscribe")
    public ResponseEntity<UserDto.Response> unsubscribe(
            @RequestParam String email,
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        return ResponseEntity.ok(userService.unsubscribe(email, codersUserId));
    }

    @GetMapping(value = "/unsubscribe", produces = "text/html")
    public org.springframework.web.servlet.ModelAndView confirmUnsubscribe(@RequestParam String token) {
        return new org.springframework.web.servlet.ModelAndView("unsubscribe", "token", token);
    }

    @PostMapping(value = "/unsubscribe/confirm", produces = "text/html")
    public org.springframework.web.servlet.ModelAndView unsubscribeFromMail(@RequestParam String token) {
        try {
            userService.unsubscribeByToken(token);
            return new org.springframework.web.servlet.ModelAndView("unsubscribe", "result", "수신을 해지했어요.");
        } catch (IllegalArgumentException invalid) {
            return new org.springframework.web.servlet.ModelAndView("unsubscribe", "result", "사용할 수 없는 링크예요. 내 구독에서 확인해주세요.");
        }
    }

    @PatchMapping("/me/pause")
    public ResponseEntity<UserDto.Response> pause(
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId,
            @RequestParam boolean paused
    ) {
        return ResponseEntity.ok(userService.setPaused(codersUserId, paused));
    }

    @PatchMapping("/resubscribe")
    public ResponseEntity<UserDto.Response> resubscribe(
            @RequestParam String email,
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        return ResponseEntity.ok(userService.resubscribe(email, codersUserId));
    }

    @PatchMapping("/location")
    public ResponseEntity<UserDto.Response> updateLocation(
            @Valid @RequestBody UserDto.UpdateLocationRequest request,
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        return ResponseEntity.ok(userService.updateLocation(request, codersUserId));
    }

    @PatchMapping("/style-preference")
    public ResponseEntity<UserDto.Response> updateStylePreference(
            @Valid @RequestBody UserDto.UpdateStylePreferenceRequest request,
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        return ResponseEntity.ok(userService.updateStylePreference(request, codersUserId));
    }

    @GetMapping("/me")
    public ResponseEntity<UserDto.Response> getCurrentSubscription(
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        return userService.findCurrentSubscription(codersUserId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PatchMapping("/me/notifications")
    public ResponseEntity<UserDto.Response> updateCurrentNotifications(
            @RequestBody UserDto.UpdateNotificationRequest request,
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        return ResponseEntity.ok(userService.updateNotificationTimes(request, codersUserId));
    }

    @PatchMapping("/me/smart-alerts")
    public ResponseEntity<UserDto.Response> updateCurrentSmartAlerts(
            @RequestBody UserDto.UpdateSmartAlertRequest request,
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        return ResponseEntity.ok(userService.updateSmartAlerts(request, codersUserId));
    }

    @DeleteMapping("/me/subscription")
    public ResponseEntity<UserDto.Response> unsubscribeCurrent(
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        UserDto.Response response = userService.unsubscribeCurrent(codersUserId);
        productFunnelMetrics.record("subscription_cancelled");
        return ResponseEntity.ok(response);
    }

    @GetMapping("/me/verification")
    public ResponseEntity<EmailVerificationService.VerificationResponse> pendingVerification(
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        return emailVerificationService.pendingForOwner(codersUserId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @DeleteMapping("/me/verification")
    public ResponseEntity<Void> deleteVerification(
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        if (codersUserId == null || codersUserId.isBlank()) throw new SecurityException("로그인 후 이용해주세요.");
        emailVerificationService.deleteForOwner(codersUserId.trim());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/me/data")
    public ResponseEntity<Void> deleteCurrentData(
            @RequestHeader(value = "X-Coders-User", required = false) String codersUserId
    ) {
        userService.deleteCurrentData(codersUserId);
        return ResponseEntity.noContent().build();
    }
}
