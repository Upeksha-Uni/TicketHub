package com.example.TicketHub.config;

import com.example.TicketHub.model.Event;
import com.example.TicketHub.model.Role;
import com.example.TicketHub.model.User;
import com.example.TicketHub.repository.EventRepository;
import com.example.TicketHub.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final EventRepository eventRepository;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(UserRepository userRepository,
                      EventRepository eventRepository,
                      PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        if (userRepository.count() == 0) {
            userRepository.saveAll(List.of(
                    new User("customer", "Demo Customer", passwordEncoder.encode("customer123"), Role.CUSTOMER),
                    new User("organizer", "Demo Organizer", passwordEncoder.encode("organizer123"), Role.ORGANIZER),
                    new User("admin", "System Admin", passwordEncoder.encode("admin123"), Role.ADMIN)
            ));
        }

        if (eventRepository.count() == 0) {
            eventRepository.saveAll(List.of(
                    new Event(
                            "Colombo Rock Night",
                            "Live rock concert",
                            "Sugathadasa Stadium",
                            LocalDateTime.now().plusDays(15),
                            100,
                            100,
                            2500.0,
                            "organizer"
                    ),
                    new Event(
                            "Kelaniya Tech Summit",
                            "One-day technology conference",
                            "University of Kelaniya Auditorium",
                            LocalDateTime.now().plusDays(30),
                            50,
                            50,
                            1500.0,
                            "organizer"
                    )
            ));
        }
    }
}
