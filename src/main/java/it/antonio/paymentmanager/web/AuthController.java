package it.antonio.paymentmanager.web;

import it.antonio.paymentmanager.entity.Friend;
import it.antonio.paymentmanager.service.FriendService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final FriendService friendService;

    @PostMapping("/login")
    public ApiDtos.LoginResponse login(@RequestBody ApiDtos.LoginBody body) {
        if (body == null) {
            throw new IllegalArgumentException("Inserisci nome e password/PIN");
        }
        Friend friend = friendService.authenticate(body.name(), body.password());
        return new ApiDtos.LoginResponse(
                friend.getAccessToken(),
                friend.getId(),
                friend.getName(),
                friend.isAdmin()
        );
    }
}
