package com.camerachain.controller.user;

import com.camerachain.security.AppUserDetails;
import com.camerachain.service.BusinessException;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.realtime.ChatService;
import com.camerachain.service.vendor.StoreService;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Controller
public class ChatController {
    private final ChatService chat;
    private final StoreService stores;

    public ChatController(ChatService chat, StoreService stores) {
        this.chat = chat;
        this.stores = stores;
    }

    @GetMapping("/messages/shop/{storeId}")
    public String customer(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long storeId, Model model) {
        model.addAttribute("shop", chat.customerShop(me.getId(), storeId));
        model.addAttribute("viewerId", me.getId());
        return "user/chat";
    }

    @GetMapping("/vendor/chat")
    public String vendor(@AuthenticationPrincipal AppUserDetails me, @RequestParam(required = false) Long storeId,
                         @RequestParam(required = false) Long buyerId, Model model) {
        var list = stores.accessibleStores(me.getId());
        if (list.isEmpty()) return "redirect:/vendor/register";
        var store = storeId == null ? list.get(0) : stores.requireAccess(me.getId(), storeId);
        var customers = chat.customers(me.getId(), store.getId());
        if (buyerId != null) chat.history(me.getId(), store.getId(), buyerId);
        model.addAttribute("shop", store);
        model.addAttribute("shopOwner", stores.isOwner(me.getId(), store));
        model.addAttribute("customers", customers);
        model.addAttribute("buyerId", buyerId);
        model.addAttribute("viewerId", me.getId());
        return "vendor/chat";
    }

    @GetMapping("/api/user/chat/{storeId}")
    @ResponseBody
    public List<ChatService.Message> history(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long storeId,
                                             @RequestParam(required = false) Long buyerId) {
        return chat.history(me.getId(), storeId, buyerId);
    }

    @PostMapping("/api/user/chat/{storeId}/read")
    @ResponseBody
    public ResponseEntity<Void> read(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long storeId,
                                     @RequestParam(required = false) Long buyerId) {
        chat.markRead(me.getId(), storeId, buyerId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/user/chat/{storeId}")
    @ResponseBody
    public ChatService.Message sendHttp(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long storeId,
                                        @RequestBody ChatCommand payload) {
        return chat.send(me.getId(), storeId, payload.buyerId(), payload.content());
    }

    @MessageMapping("/chat")
    public void sendSocket(Authentication authentication, ChatCommand payload) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AppUserDetails user)) {
            throw new AccessDeniedException("Phiên WebSocket cần đăng nhập");
        }
        chat.send(user.getId(), payload.storeId(), payload.buyerId(), payload.content());
    }

    @MessageExceptionHandler({BusinessException.class, NotFoundException.class})
    @SendToUser(destinations = "/queue/chat-errors", broadcast = false)
    public Map<String, String> chatError(RuntimeException error) {
        return Map.of("error", error.getMessage());
    }

    public record ChatCommand(Long storeId, Long buyerId, String content) { }
}
