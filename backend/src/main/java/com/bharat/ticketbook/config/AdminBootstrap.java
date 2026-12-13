package com.bharat.ticketbook.config;

import com.bharat.ticketbook.user.User;
import com.bharat.ticketbook.user.UserRepository;
import com.bharat.ticketbook.user.UserRole;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminBootstrap implements ApplicationRunner {

    private final AdminProperties adminProperties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!StringUtils.hasText(adminProperties.email()) || !StringUtils.hasText(adminProperties.password())) {
            log.info("No bootstrap admin configured (app.admin.email / app.admin.password not set)");
            return;
        }

        String email = adminProperties.email().trim();
        if (userRepository.findByEmail(email).isPresent()) {
            log.info("Bootstrap admin {} already exists, nothing to do", email);
            return;
        }

        userRepository.save(new User("Administrator", email,
                passwordEncoder.encode(adminProperties.password()), null, UserRole.ADMIN));
        log.info("Created bootstrap admin {}", email);
    }
}