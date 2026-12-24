package com.centauri.securemessage.controller;

import com.centauri.securemessage.dto.MessageDetail;
import com.centauri.securemessage.dto.MessageSummary;
import com.centauri.securemessage.dto.SendMessageRequest;
import com.centauri.securemessage.exception.InvalidFieldsException;
import com.centauri.securemessage.exception.MessageNotFoundException;
import com.centauri.securemessage.service.MessageService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/messages")
public class MessageController {
    private final MessageService service;

    public MessageController(MessageService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    MessageDetail send(Principal principal, @Valid @RequestBody SendMessageRequest request, BindingResult result) {
        Map<String, String> errors = new LinkedHashMap<>();
        result.getFieldErrors().forEach(e -> errors.putIfAbsent(e.getField(), e.getDefaultMessage()));
        return service.send(principal.getName(), request, errors);
    }

    @GetMapping
    List<MessageSummary> list(Principal principal, @RequestParam(required = false) String box) {
        var selected = switch (box == null ? "" : box) {
            case "inbox" -> MessageService.Box.INBOX;
            case "sent" -> MessageService.Box.SENT;
            default -> throw new InvalidFieldsException(Map.of("box", "must be inbox or sent"));
        };
        return service.list(principal.getName(), selected);
    }

    @GetMapping("/{id}")
    MessageDetail open(Principal principal, @PathVariable String id) {
        long messageId;
        try {
            messageId = Long.parseLong(id);
        } catch (NumberFormatException e) {
            throw new MessageNotFoundException();
        }
        return service.open(principal.getName(), messageId);
    }
}
