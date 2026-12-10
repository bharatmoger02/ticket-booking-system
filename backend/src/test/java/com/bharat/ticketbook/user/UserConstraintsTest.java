package com.bharat.ticketbook.user;

import com.bharat.ticketbook.SqlStates;
import com.bharat.ticketbook.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class UserConstraintsTest {

    @Autowired
    UserRepository userRepository;

    /** Small helper so each test only states what matters: the email and phone. */
    private User user(String email, String phone) {
        return new User("Test User", email, "hash", phone, UserRole.CUSTOMER);
    }

    @Test
    void emailIsUniqueIgnoringCase() {
        userRepository.saveAndFlush(user("Test@Example.com", null));

        // Same email, different case -> blocked by idx_users_email_lower
        assertThatThrownBy(() -> userRepository.saveAndFlush(user("test@example.com", null)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(ex -> assertThat(SqlStates.of(ex)).isEqualTo(SqlStates.UNIQUE_VIOLATION));
    }

    @Test
    void blankPhoneIsRejected() {
        // '' is not NULL: it would also collide with the next user who sends ''.
        // The service will turn blank input into null; this proves the DB blocks it anyway.
        assertThatThrownBy(() -> userRepository.saveAndFlush(user("a@example.com", "")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(ex -> assertThat(SqlStates.of(ex)).isEqualTo(SqlStates.CHECK_VIOLATION));
    }

    @Test
    void usersWithoutPhoneCanCoexist() {
        // UNIQUE(phone) allows any number of NULLs
        userRepository.saveAndFlush(user("a@example.com", null));
        userRepository.saveAndFlush(user("b@example.com", null));

        assertThat(userRepository.count()).isEqualTo(2);
    }

    @Test
    void findByEmailIgnoresCase() {
        User saved = userRepository.saveAndFlush(user("Test@Example.com", null));

        assertThat(userRepository.findByEmail("TEST@example.COM"))
                .isPresent()
                .get()
                .extracting(User::getId)
                .isEqualTo(saved.getId());
    }
}