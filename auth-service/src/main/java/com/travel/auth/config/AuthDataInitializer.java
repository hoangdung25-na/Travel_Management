package com.travel.auth.config;

import com.travel.auth.constant.AccountStatus;
import com.travel.auth.constant.RoleCode;
import com.travel.auth.entity.RoleEntity;
import com.travel.auth.entity.UserEntity;
import com.travel.auth.entity.UserProfileEntity;
import com.travel.auth.repository.RoleRepository;
import com.travel.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Component
@Profile({"dev", "local", "default"})
@RequiredArgsConstructor
@Slf4j
public class AuthDataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;

    @Value("${app.seed.default-password:12345678}")
    private String defaultSeedPassword;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Override
    @Transactional
    public void run(String... args) {
        log.info("Khởi tạo vai trò và tài khoản hệ thống mặc định (dev profile)...");

        RoleEntity roleAdmin = roleRepository.findByCode(RoleCode.ROLE_ADMIN)
                .orElseGet(() -> roleRepository.save(RoleEntity.builder()
                        .code(RoleCode.ROLE_ADMIN)
                        .description("System Administrator")
                        .build()));

        RoleEntity roleTourist = roleRepository.findByCode(RoleCode.ROLE_TOURIST)
                .orElseGet(() -> roleRepository.save(RoleEntity.builder()
                        .code(RoleCode.ROLE_TOURIST)
                        .description("Standard Tourist")
                        .build()));

        RoleEntity roleGuide = roleRepository.findByCode(RoleCode.ROLE_GUIDE)
                .orElseGet(() -> roleRepository.save(RoleEntity.builder()
                        .code(RoleCode.ROLE_GUIDE)
                        .description("Tour Guide")
                        .build()));

        seedUserIfAbsent("admin@example.com", "Quản Trị Viên Hệ Thống", "0988888888", AccountStatus.ACTIVE, roleAdmin);
        seedUserIfAbsent("tourist@example.com", "Nguyễn Văn Tourist", "0901234567", AccountStatus.ACTIVE, roleTourist);
        seedUserIfAbsent("tourist2@example.com", "Lê Thị Du Khách Hai", "0902222333", AccountStatus.ACTIVE, roleTourist);
        seedUserIfAbsent("guide@example.com", "Trần Văn Hướng Dẫn", "0912345678", AccountStatus.ACTIVE, roleGuide);
        seedUserIfAbsent("blocked@example.com", "Tài Khoản Bị Khóa", "0909999888", AccountStatus.BLOCKED, roleTourist);
    }

    private void seedUserIfAbsent(String email, String fullName, String phone, AccountStatus status, RoleEntity role) {
        if (userRepository.existsByEmail(email)) {
            return;
        }
        UserEntity user = UserEntity.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(defaultSeedPassword))
                .status(status)
                .roles(Set.of(role))
                .build();
        UserProfileEntity profile = UserProfileEntity.builder()
                .user(user)
                .fullName(fullName)
                .phoneNumber(phone)
                .build();
        user.setProfile(profile);
        userRepository.save(user);
        log.info("Đã khởi tạo tài khoản mẫu: {} (status={})", email, status);
    }
}
