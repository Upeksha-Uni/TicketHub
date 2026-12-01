package com.example.TicketHub.service;

import com.example.TicketHub.config.ApiException;
import com.example.TicketHub.dto.AuthResponse;
import com.example.TicketHub.dto.LoginRequest;
import com.example.TicketHub.dto.RegisterRequest;
import com.example.TicketHub.dto.UserResponse;
import com.example.TicketHub.dto.UserUpdateRequest;
import com.example.TicketHub.model.Role;
import com.example.TicketHub.model.User;
import com.example.TicketHub.repository.ReservationRepository;
import com.example.TicketHub.repository.UserRepository;
import com.example.TicketHub.security.JwtUtil;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final ReservationRepository reservationRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AuthenticationManager authenticationManager;

    public AuthService(UserRepository userRepository,
                       ReservationRepository reservationRepository,
                       PasswordEncoder passwordEncoder,
                       JwtUtil jwtUtil,
                       AuthenticationManager authenticationManager) {
        this.userRepository = userRepository;
        this.reservationRepository = reservationRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.authenticationManager = authenticationManager;
    }

    public AuthResponse register(RegisterRequest req, Authentication currentAuth) {
        if (isBlank(req.getUsername()) || isBlank(req.getFullName()) || isBlank(req.getPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Username, full name, and password are required");
        }

        String username = req.getUsername().trim();
        if (userRepository.existsByUsername(username)) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already exists");
        }

        Role role = Role.CUSTOMER;
        if (!isBlank(req.getRole())) {
            try {
                role = Role.valueOf(req.getRole().trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid role");
            }
        }

        if (role != Role.CUSTOMER && !isAdmin(currentAuth)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only ADMIN can create users with role " + role);
        }

        User user = new User(
                username,
                req.getFullName().trim(),
                passwordEncoder.encode(req.getPassword()),
                role
        );
        userRepository.save(user);

        String token = jwtUtil.generateToken(user);
        return new AuthResponse(token, user.getUsername(), user.getFullName(), user.getRole().name());
    }

    public AuthResponse login(LoginRequest req) {
        if (isBlank(req.getUsername()) || isBlank(req.getPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Username and password are required");
        }

        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.getUsername().trim(), req.getPassword())
        );

        User user = userRepository.findByUsername(req.getUsername().trim())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid username or password"));

        String token = jwtUtil.generateToken(user);
        return new AuthResponse(token, user.getUsername(), user.getFullName(), user.getRole().name());
    }

    public List<UserResponse> getAllUsers() {
        return userRepository.findAll().stream()
                .map(this::toUserResponse)
                .toList();
    }

    public UserResponse updateUser(String id, UserUpdateRequest req) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        if (!isBlank(req.getFullName())) {
            user.setFullName(req.getFullName().trim());
        }
        if (!isBlank(req.getRole())) {
            try {
                user.setRole(Role.valueOf(req.getRole().trim().toUpperCase()));
            } catch (IllegalArgumentException ex) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid role");
            }
        }
        if (!isBlank(req.getPassword())) {
            user.setPassword(passwordEncoder.encode(req.getPassword()));
        }

        return toUserResponse(userRepository.save(user));
    }

    public void deleteUser(String id, String currentAdminUsername) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        if (user.getUsername().equals(currentAdminUsername)) {
            throw new ApiException(HttpStatus.CONFLICT, "You cannot delete your own admin account");
        }

        if (reservationRepository.existsByCustomerUsernameAndStatus(user.getUsername(), "CONFIRMED")) {
            throw new ApiException(HttpStatus.CONFLICT, "Cannot delete user who has confirmed reservations");
        }

        userRepository.delete(user);
    }

    private UserResponse toUserResponse(User user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getFullName(), user.getRole().name());
    }

    private boolean isAdmin(Authentication auth) {
        return auth != null && auth.isAuthenticated()
                && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
