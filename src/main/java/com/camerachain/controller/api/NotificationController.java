package com.camerachain.controller.api;

import com.camerachain.security.AppUserDetails;
import com.camerachain.service.realtime.NotifyService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/user/notifications")
public class NotificationController {
    private final NotifyService notifications;

    public NotificationController(NotifyService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public NotifyService.Inbox list(@AuthenticationPrincipal AppUserDetails me) {
        return notifications.list(me.getId());
    }

    @PostMapping("/read")
    public ResponseEntity<Void> read(@AuthenticationPrincipal AppUserDetails me) {
        notifications.markRead(me.getId());
        return ResponseEntity.noContent().build();
    }
}
