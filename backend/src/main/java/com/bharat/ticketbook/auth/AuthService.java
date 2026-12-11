package com.bharat.ticketbook.auth;

import com.bharat.ticketbook.user.User;
import com.bharat.ticketbook.user.UserRepository;
import com.bharat.ticketbook.user.UserResponse;
import com.bharat.ticketbook.user.UserRole;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public UserResponse register(RegisterRequest request) {
        User user = new User(
                request.name().trim(),
                request.email().trim(),
                passwordEncoder.encode(request.password()),
                request.phone(),
                UserRole.CUSTOMER);

        // A duplicate email/phone fails here with DataIntegrityViolationException,
        // which GlobalExceptionHandler turns into 409 using the constraint name.
        return UserResponse.from(userRepository.saveAndFlush(user));
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}