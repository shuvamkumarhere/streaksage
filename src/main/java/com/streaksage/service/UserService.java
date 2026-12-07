package com.streaksage.service;

import com.streaksage.dto.RegisterRequest;
import com.streaksage.entity.User;
import com.streaksage.exception.BadRequestException;
import com.streaksage.exception.ConflictException;
import com.streaksage.exception.NotFoundException;
import com.streaksage.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public User register(RegisterRequest req) {
        String username = req.getUsername().trim();
        String email = req.getEmail().trim().toLowerCase();
        if (userRepository.existsByUsername(username)) {
            throw new ConflictException("Username already taken: " + username);
        }
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email already registered: " + email);
        }
        String tz = req.getTimezone() == null || req.getTimezone().trim().isEmpty() ? "UTC" : req.getTimezone();
        try {
            ZoneId.of(tz);
        } catch (DateTimeException e) {
            throw new BadRequestException("Unknown timezone: " + tz);
        }
        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.getPassword()));
        user.setTimezone(tz);
        return userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public Optional<User> findByLogin(String login) {
        String l = login.trim();
        return l.contains("@") ? userRepository.findByEmailIgnoreCase(l) : userRepository.findByUsername(l);
    }

    @Transactional(readOnly = true)
    public User get(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found: " + userId));
    }
}
