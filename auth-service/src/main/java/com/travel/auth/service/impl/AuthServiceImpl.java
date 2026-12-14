package com.travel.auth.service.impl;

import com.travel.auth.constant.AccountStatus;
import com.travel.auth.constant.AccountType;
import com.travel.auth.constant.RoleCode;
import com.travel.auth.dto.AdminUpdateUserRequest;
import com.travel.auth.dto.GoogleLoginRequest;
import com.travel.auth.dto.LoginRequest;
import com.travel.auth.dto.RefreshTokenRequest;
import com.travel.auth.dto.RegisterRequest;
import com.travel.auth.dto.ResetPasswordRequest;
import com.travel.auth.dto.UpdateProfileRequest;
import com.travel.auth.entity.RoleEntity;
import com.travel.auth.entity.UserEntity;
import com.travel.auth.entity.UserProfileEntity;
import com.travel.auth.mapper.UserMapper;
import com.travel.auth.repository.RoleRepository;
import com.travel.auth.repository.UserProfileRepository;
import com.travel.auth.repository.UserRepository;
import com.travel.auth.service.AuthService;
import com.travel.auth.service.EmailService;
import com.travel.auth.service.JwtTokenService;
import com.travel.auth.service.RefreshTokenStore;
import com.travel.auth.viewmodel.AuthTokenVm;
import com.travel.auth.viewmodel.UserProfileVm;
import com.travel.auth.viewmodel.UserVm;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import com.travel.common.storage.service.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {

    private static final String OTP_KEY_PREFIX = "auth:otp:";
    private static final String OTP_ATTEMPTS_PREFIX = "auth:otp:attempts:";
    private static final String OTP_COOLDOWN_PREFIX = "auth:otp:cooldown:";
    private static final String RESET_TOKEN_PREFIX = "auth:reset:";
    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final Duration OTP_TTL = Duration.ofMinutes(5);
    private static final Duration OTP_COOLDOWN_TTL = Duration.ofSeconds(60);
    private static final Duration RESET_TOKEN_TTL = Duration.ofMinutes(10);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;
    private final RoleRepository roleRepository;
    private final UserMapper userMapper;
    private final EmailService emailService;
    private final JwtTokenService jwtTokenService;
    private final RefreshTokenStore refreshTokenStore;
    private final StringRedisTemplate redisTemplate;
    private final StorageService storageService;

    private static final long MAX_AVATAR_BYTES = 5L * 1024 * 1024;
    private static final Set<String> ALLOWED_AVATAR_MIMES = Set.of(
            "image/jpeg", "image/png", "image/webp", "image/gif"
    );

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Autowired(required = false)
    private TransactionTemplate transactionTemplate;

    private <T> T executeInTx(Supplier<T> action) {
        if (transactionTemplate != null) {
            return transactionTemplate.execute(status -> action.get());
        }
        return action.get();
    }

    @Override
    @Transactional
    public UserVm register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.getEmail());
        log.info("Processing user registration for email: {}", normalizedEmail);

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw BusinessException.of(ErrorCode.AUTH_EMAIL_EXISTS, "Email đã được sử dụng bởi tài khoản khác: " + normalizedEmail);
        }

        RoleCode targetRoleCode = (request.getAccountType() == AccountType.GUIDE)
                ? RoleCode.ROLE_GUIDE
                : RoleCode.ROLE_TOURIST;

        AccountStatus initialStatus = (request.getAccountType() == AccountType.GUIDE)
                ? AccountStatus.PENDING_APPROVAL
                : AccountStatus.ACTIVE;

        RoleEntity role = roleRepository.findByCode(targetRoleCode)
                .orElseGet(() -> roleRepository.save(RoleEntity.builder()
                        .code(targetRoleCode)
                        .description("Default system role for " + targetRoleCode)
                        .build()));

        Set<RoleEntity> roles = new HashSet<>();
        roles.add(role);

        UserEntity userEntity = UserEntity.builder()
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .status(initialStatus)
                .roles(roles)
                .build();

        UserProfileEntity profileEntity = UserProfileEntity.builder()
                .user(userEntity)
                .fullName(request.getFullName().trim())
                .phoneNumber(request.getPhoneNumber())
                .build();

        userEntity.setProfile(profileEntity);

        UserEntity savedUser = userRepository.save(userEntity);
        log.info("Successfully registered user with ID: {}, status: {}", savedUser.getId(), savedUser.getStatus());

        return userMapper.toUserVm(savedUser);
    }

    @Override
    @Transactional(readOnly = true)
    public AuthTokenVm login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.getUsername());
        log.info("Processing login for username: {}", normalizedEmail);

        UserEntity user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> BusinessException.of(ErrorCode.AUTH_INVALID_CREDENTIALS, "Email hoặc mật khẩu không chính xác"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw BusinessException.of(ErrorCode.AUTH_INVALID_CREDENTIALS, "Email hoặc mật khẩu không chính xác");
        }

        assertAccountActive(user);
        return issueTokenPair(user);
    }

    @Override
    @Transactional(readOnly = true)
    public AuthTokenVm refreshToken(RefreshTokenRequest request) {
        log.info("Processing refresh token rotation request");
        String rawRefreshToken = request.getRefreshToken();
        try {
            UUID userId = refreshTokenStore.consume(rawRefreshToken);
            UserEntity user = userRepository.findById(userId)
                    .orElseThrow(() -> BusinessException.of(ErrorCode.AUTH_TOKEN_INVALID, "Tài khoản không tồn tại"));
            assertAccountActive(user);
            AuthTokenVm rotated = issueTokenPair(user);
            refreshTokenStore.cacheGraceRotatedPair(rawRefreshToken, rotated);
            return rotated;
        } catch (BusinessException ex) {
            // Chống race condition khi nhiều request đồng thời gửi cùng 1 refresh token cũ trong 5 giây
            return refreshTokenStore.getGraceRotatedPair(rawRefreshToken)
                    .orElseThrow(() -> ex);
        }
    }

    @Override
    public void logout(String refreshToken) {
        refreshTokenStore.revoke(refreshToken);
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileVm getProfile(UUID userId) {
        log.info("Fetching profile for user ID: {}", userId);
        UserProfileEntity profile = userProfileRepository.findByUserId(userId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.AUTH_USER_NOT_FOUND, "Không tìm thấy hồ sơ người dùng cho ID: " + userId));

        return userMapper.toUserProfileVm(profile);
    }

    @Override
    @Transactional
    public UserProfileVm updateProfile(UUID userId, UpdateProfileRequest request) {
        log.info("Updating profile for user ID: {}", userId);

        UserProfileEntity profile = userProfileRepository.findByUserId(userId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.AUTH_USER_NOT_FOUND, "Không tìm thấy hồ sơ người dùng cho ID: " + userId));

        if (request.getFullName() != null && !request.getFullName().isBlank()) {
            profile.setFullName(request.getFullName().trim());
        }
        if (request.getPhoneNumber() != null) {
            profile.setPhoneNumber(request.getPhoneNumber().isBlank() ? null : request.getPhoneNumber().trim());
        }
        if (request.getDateOfBirth() != null) {
            profile.setDateOfBirth(request.getDateOfBirth());
        }
        if (request.getEmergencyContact() != null) {
            profile.setEmergencyContact(request.getEmergencyContact().isBlank() ? null : request.getEmergencyContact().trim());
        }

        UserProfileEntity updatedProfile = userProfileRepository.save(profile);
        return userMapper.toUserProfileVm(updatedProfile);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public UserProfileVm uploadAvatar(UUID userId, MultipartFile avatarFile) {
        log.info("Uploading avatar for user ID: {}", userId);

        if (avatarFile == null || avatarFile.isEmpty()) {
            throw BusinessException.badRequest("Vui lòng chọn tệp ảnh đại diện hợp lệ");
        }
        if (avatarFile.getSize() > MAX_AVATAR_BYTES) {
            throw BusinessException.badRequest("Kích thước ảnh đại diện tối đa 5MB");
        }

        String declaredContentType = avatarFile.getContentType();
        if (declaredContentType == null || !ALLOWED_AVATAR_MIMES.contains(declaredContentType.toLowerCase(Locale.ROOT))) {
            throw BusinessException.badRequest("Chỉ hỗ trợ định dạng ảnh JPEG, PNG, WEBP hoặc GIF");
        }

        String publicUrl;
        try (BufferedInputStream bufferedIn = new BufferedInputStream(avatarFile.getInputStream())) {
            bufferedIn.mark(16);
            byte[] header = bufferedIn.readNBytes(12);
            String detectedExt = detectImageExtensionByMagicBytes(header);
            if (detectedExt == null) {
                throw BusinessException.badRequest("Nội dung tệp không phải là ảnh hợp lệ (JPEG/PNG/WEBP/GIF)");
            }
            bufferedIn.reset();

            // Upload MinIO BÊN NGOÀI DB Transaction để không giữ HikariCP connection qua network I/O
            String objectName = userId + "/" + UUID.randomUUID() + detectedExt;
            publicUrl = storageService.uploadFile(objectName, bufferedIn, declaredContentType.toLowerCase(Locale.ROOT));
        } catch (BusinessException ex) {
            throw ex;
        } catch (IOException e) {
            throw BusinessException.badRequest("Không thể đọc dữ liệu tệp ảnh tải lên");
        }

        return executeInTx(() -> {
            UserProfileEntity profile = userProfileRepository.findByUserId(userId)
                    .orElseThrow(() -> BusinessException.of(ErrorCode.AUTH_USER_NOT_FOUND, "Không tìm thấy hồ sơ người dùng cho ID: " + userId));
            profile.setAvatarUrl(publicUrl);
            UserProfileEntity updatedProfile = userProfileRepository.save(profile);
            return userMapper.toUserProfileVm(updatedProfile);
        });
    }

    private String detectImageExtensionByMagicBytes(byte[] bytes) {
        if (bytes.length < 12) {
            return null;
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return ".png";
        }
        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }
        // GIF: GIF87a or GIF89a
        if (bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == '8'
                && (bytes[4] == '7' || bytes[4] == '9') && bytes[5] == 'a') {
            return ".gif";
        }
        // WEBP: RIFF....WEBP
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return ".webp";
        }
        return null;
    }

    @Override
    @Transactional
    public UserVm updateUserStatus(UUID userId, AccountStatus status) {
        log.info("Updating status for user ID: {} to {}", userId, status);

        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.AUTH_USER_NOT_FOUND, "Không tìm thấy người dùng cho ID: " + userId));

        if ("admin@example.com".equalsIgnoreCase(user.getEmail()) && status != AccountStatus.ACTIVE) {
            throw BusinessException.badRequest("Không được phép khóa tài khoản Quản Trị Viên mặc định");
        }

        user.setStatus(status);
        UserEntity updatedUser = userRepository.save(user);
        if (status == AccountStatus.BLOCKED) {
            refreshTokenStore.revokeAllForUser(userId);
        }

        return userMapper.toUserVm(updatedUser);
    }

    @Override
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<UserVm> getAllUsers(
            String keyword,
            RoleCode role,
            AccountStatus status,
            org.springframework.data.domain.Pageable pageable) {
        log.info("Admin fetching paginated users: page={}, size={}, role={}, status={}, keyword={}",
                pageable.getPageNumber(), pageable.getPageSize(), role, status, keyword);
        String keywordPattern = (keyword != null && !keyword.isBlank())
                ? "%" + keyword.trim().toLowerCase() + "%"
                : null;
        return userRepository.searchAdminUsers(keywordPattern, role, status, pageable)
                .map(userMapper::toUserVm);
    }

    @Override
    @Transactional
    public UserVm adminUpdateUser(UUID userId, AdminUpdateUserRequest request) {
        log.info("Admin updating user details for user ID: {}", userId);
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.AUTH_USER_NOT_FOUND, "Không tìm thấy người dùng cho ID: " + userId));

        boolean isDefaultAdmin = "admin@example.com".equalsIgnoreCase(user.getEmail());

        if (request.getFullName() != null && !request.getFullName().isBlank()) {
            if (user.getProfile() == null) {
                user.setProfile(UserProfileEntity.builder().user(user).fullName(request.getFullName().trim()).build());
            } else {
                user.getProfile().setFullName(request.getFullName().trim());
            }
        }

        if (request.getPhoneNumber() != null && user.getProfile() != null) {
            user.getProfile().setPhoneNumber(request.getPhoneNumber().trim());
        }

        if (request.getStatus() != null) {
            if (isDefaultAdmin && request.getStatus() != AccountStatus.ACTIVE) {
                throw BusinessException.badRequest("Không được phép khóa tài khoản Quản Trị Viên mặc định");
            }
            user.setStatus(request.getStatus());
        }

        if (request.getRoles() != null && !request.getRoles().isEmpty()) {
            if (isDefaultAdmin && !request.getRoles().contains(RoleCode.ROLE_ADMIN)) {
                throw BusinessException.badRequest("Không được phép gỡ quyền ROLE_ADMIN của tài khoản mặc định");
            }
            Set<RoleEntity> newRoles = new HashSet<>();
            for (RoleCode roleCode : request.getRoles()) {
                roleRepository.findByCode(roleCode).ifPresent(newRoles::add);
            }
            if (!newRoles.isEmpty()) {
                user.setRoles(newRoles);
            }
        }

        UserEntity savedUser = userRepository.save(user);
        if (savedUser.getStatus() == AccountStatus.BLOCKED) {
            refreshTokenStore.revokeAllForUser(userId);
        }
        return userMapper.toUserVm(savedUser);
    }

    @Override
    @Transactional
    public void adminDeleteUser(UUID userId) {
        log.info("Admin deleting user ID: {}", userId);
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.AUTH_USER_NOT_FOUND, "Không tìm thấy người dùng cho ID: " + userId));

        if ("admin@example.com".equalsIgnoreCase(user.getEmail())) {
            throw BusinessException.badRequest("Không được phép xóa tài khoản Quản Trị Viên mặc định");
        }

        userRepository.delete(user);
        log.info("Đã xóa người dùng thành công ID: {}", userId);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AuthTokenVm loginWithGoogle(GoogleLoginRequest request) {
        // Xác thực Google ID Token (gọi mạng lấy Google JWKS) BÊN NGOÀI DB Transaction
        Jwt googleJwt = jwtTokenService.verifyGoogleIdToken(request.getIdToken());
        String email = normalizeEmail(googleJwt.getClaimAsString("email"));
        String fullName = googleJwt.getClaimAsString("name");
        String picture = googleJwt.getClaimAsString("picture");

        log.info("Verified Google ID token for email: {}", email);

        UserEntity user = executeInTx(() -> {
            RoleEntity role = roleRepository.findByCode(RoleCode.ROLE_TOURIST)
                    .orElseGet(() -> roleRepository.save(RoleEntity.builder()
                            .code(RoleCode.ROLE_TOURIST)
                            .description("Default system role for ROLE_TOURIST")
                            .build()));

            UserEntity resolved = userRepository.findByEmail(email).orElseGet(() -> {
                Set<RoleEntity> roles = new HashSet<>();
                roles.add(role);

                UserEntity newUser = UserEntity.builder()
                        .email(email)
                        .passwordHash(passwordEncoder.encode(UUID.randomUUID().toString()))
                        .status(AccountStatus.ACTIVE)
                        .roles(roles)
                        .build();

                UserProfileEntity profile = UserProfileEntity.builder()
                        .user(newUser)
                        .fullName(fullName != null && !fullName.isBlank() ? fullName.trim() : email.split("@")[0])
                        .avatarUrl(picture)
                        .build();

                newUser.setProfile(profile);
                return userRepository.save(newUser);
            });
            // Khởi tạo lazy roles trước khi đóng DB TX để issueTokenPair đọc an toàn ngoài TX
            if (resolved.getRoles() != null) {
                resolved.getRoles().size();
            }
            return resolved;
        });

        assertAccountActive(user);
        return issueTokenPair(user);
    }

    @Override
    public void sendForgotPasswordOtp(String email) {
        String normalizedEmail = normalizeEmail(email);
        log.info("Processing forgot password OTP request for email: {}", normalizedEmail);

        String cooldownKey = OTP_COOLDOWN_PREFIX + normalizedEmail;
        if (Boolean.TRUE.equals(redisTemplate.hasKey(cooldownKey))) {
            throw BusinessException.badRequest("Vui lòng đợi 60 giây trước khi yêu cầu gửi lại mã OTP.");
        }

        // Chống dò email (account enumeration): nếu email không tồn tại vẫn kết thúc im lặng sau khi đặt cooldown
        redisTemplate.opsForValue().set(cooldownKey, "1", OTP_COOLDOWN_TTL);
        if (!userRepository.existsByEmail(normalizedEmail)) {
            log.info("Forgot password requested for non-existent email (silent return)");
            return;
        }

        String otp = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        redisTemplate.opsForValue().set(OTP_KEY_PREFIX + normalizedEmail, RefreshTokenStore.sha256Hex(otp), OTP_TTL);
        redisTemplate.opsForValue().set(OTP_ATTEMPTS_PREFIX + normalizedEmail, "0", OTP_TTL);

        // Gửi SMTP bất đồng bộ để không block HTTP thread 5s và đóng timing enumeration side-channel
        CompletableFuture.runAsync(() -> {
            try {
                emailService.sendOtpEmail(normalizedEmail, otp);
            } catch (Exception ex) {
                log.error("Lỗi gửi email OTP bất đồng bộ cho {}: {}", normalizedEmail, ex.getMessage());
            }
        });
    }

    @Override
    public String verifyForgotPasswordOtp(String email, String otp) {
        String normalizedEmail = normalizeEmail(email);
        String otpKey = OTP_KEY_PREFIX + normalizedEmail;
        String attemptsKey = OTP_ATTEMPTS_PREFIX + normalizedEmail;

        String expectedHash = redisTemplate.opsForValue().get(otpKey);
        if (expectedHash == null || expectedHash.isBlank()) {
            throw BusinessException.badRequest("Mã OTP đã hết hạn hoặc không tồn tại. Vui lòng lấy mã mới.");
        }

        Long attempts = redisTemplate.opsForValue().increment(attemptsKey);
        if (attempts != null && attempts > MAX_OTP_ATTEMPTS) {
            redisTemplate.delete(otpKey);
            redisTemplate.delete(attemptsKey);
            throw BusinessException.badRequest("Bạn đã nhập sai mã OTP quá 5 lần. Mã đã bị hủy, vui lòng lấy mã mới.");
        }

        String actualHash = RefreshTokenStore.sha256Hex(otp == null ? "" : otp.trim());
        boolean matched = MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.UTF_8),
                actualHash.getBytes(StandardCharsets.UTF_8)
        );
        if (!matched) {
            if (attempts != null && attempts >= MAX_OTP_ATTEMPTS) {
                redisTemplate.delete(otpKey);
                redisTemplate.delete(attemptsKey);
                throw BusinessException.badRequest("Bạn đã nhập sai mã OTP quá 5 lần. Mã đã bị hủy, vui lòng lấy mã mới.");
            }
            throw BusinessException.badRequest("Mã OTP không chính xác.");
        }

        // OTP hợp lệ -> xóa OTP và cấp resetToken dùng 1 lần
        redisTemplate.delete(otpKey);
        redisTemplate.delete(attemptsKey);

        byte[] tokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(tokenBytes);
        String resetToken = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        redisTemplate.opsForValue().set(
                RESET_TOKEN_PREFIX + normalizedEmail,
                RefreshTokenStore.sha256Hex(resetToken),
                RESET_TOKEN_TTL
        );
        return resetToken;
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String normalizedEmail = normalizeEmail(request.getEmail());
        log.info("Resetting password for email: {}", normalizedEmail);

        String resetKey = RESET_TOKEN_PREFIX + normalizedEmail;
        String expectedTokenHash = redisTemplate.opsForValue().getAndDelete(resetKey);
        if (expectedTokenHash == null || expectedTokenHash.isBlank()) {
            throw BusinessException.badRequest("Phiên đặt lại mật khẩu đã hết hạn hoặc không hợp lệ. Vui lòng xác thực lại OTP.");
        }

        String actualTokenHash = RefreshTokenStore.sha256Hex(request.getResetToken().trim());
        if (!MessageDigest.isEqual(
                expectedTokenHash.getBytes(StandardCharsets.UTF_8),
                actualTokenHash.getBytes(StandardCharsets.UTF_8))) {
            throw BusinessException.badRequest("Mã đặt lại mật khẩu không hợp lệ.");
        }

        UserEntity user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> BusinessException.badRequest("Tài khoản không tồn tại"));

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        refreshTokenStore.revokeAllForUser(user.getId());
        log.info("Cập nhật mật khẩu mới và thu hồi toàn bộ phiên cũ thành công cho user: {}", normalizedEmail);
    }

    private void assertAccountActive(UserEntity user) {
        if (user.getStatus() == AccountStatus.BLOCKED) {
            throw BusinessException.of(ErrorCode.FORBIDDEN, "Tài khoản đang bị khóa. Vui lòng liên hệ quản trị viên.");
        }
        if (user.getStatus() == AccountStatus.PENDING_APPROVAL) {
            throw BusinessException.of(ErrorCode.FORBIDDEN, "Tài khoản đang chờ quản trị viên phê duyệt.");
        }
    }

    private AuthTokenVm issueTokenPair(UserEntity user) {
        String accessToken = jwtTokenService.generateAccessToken(user);
        String refreshToken = refreshTokenStore.issue(user.getId());
        return AuthTokenVm.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(jwtTokenService.getAccessTtlSeconds())
                .build();
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
