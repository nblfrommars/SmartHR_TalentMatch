package com.hr.user.cv.service.impl;
import com.hr.user.cv.service.UserService;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hr.user.cv.repository.UserRepository;
import com.hr.user.cv.repository.CVProfileRepository;
import com.hr.user.cv.repository.HRProfileRepository;
import com.hr.user.cv.repository.LocationRepository;
import com.hr.user.cv.repository.SkillRepository;
import com.hr.user.cv.entity.User;
import com.hr.user.cv.entity.HRProfile;
import com.hr.user.cv.entity.CVProfile;
import com.hr.user.cv.entity.Skill;
import com.hr.user.cv.enums.UserRole;
import com.hr.user.cv.enums.Gender;
import com.hr.user.cv.enums.SkillStatus;
import com.hr.user.cv.dto.request.CreateUserRequest;
import com.hr.user.cv.dto.request.RegisterUserRequest;
import com.hr.user.cv.dto.request.CVSkillRequest;
import com.hr.user.cv.dto.response.UserResponse;
import com.hr.user.cv.dto.response.UserContextResponse;
import com.hr.user.cv.dto.response.CVDetailResponse;
import com.hr.user.cv.dto.response.CVSkillResponse;
import com.hr.user.cv.mapper.UserMapper;
import com.hr.user.cv.integration.KeycloakAdminClient;
import com.hr.user.cv.event.CVProfileEventMapper;
import com.hr.user.cv.event.CVProfileEventPublisher;
import com.hr.user.cv.event.CVProfileEventType;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private static final Logger log = LoggerFactory.getLogger(UserServiceImpl.class);

    private final UserRepository userRepository;
    private final CVProfileRepository cvProfileRepository;
    private final HRProfileRepository hrProfileRepository;
    private final LocationRepository locationRepository;
    private final SkillRepository skillRepository;
    private final UserMapper userMapper;
    private final KeycloakAdminClient keycloakAdminClient;
    private final CVProfileEventPublisher eventPublisher;
    private final CVProfileEventMapper cvEventMapper;

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> getAll() {
        return userRepository.findAll().stream().map(this::toResponse).toList();
    }

    /**
     * ADMIN tạo tài khoản: đi qua Keycloak như đăng ký (trước đây chỉ ghi user_db nên user không đăng nhập
     * được). Mật khẩu là mật khẩu tạm, Keycloak bắt đổi ở lần đăng nhập đầu. HR do ADMIN tạo được duyệt luôn.
     */
    @Override
    @Transactional
    public UserResponse save(RegisterUserRequest req) {
        return createWithKeycloak(req, true, true);
    }

    /**
     * Tự đăng ký. USER có role ngay. HR thì chưa được gán role HR trên Keycloak (hr_profile.is_verified = false)
     * cho tới khi ADMIN duyệt: chưa đăng tin hay xem ứng viên được.
     */
    @Override
    @Transactional
    public UserResponse register(RegisterUserRequest req) {
        // Endpoint công khai: chỉ nhận thông tin tài khoản. CV (file, kỹ năng...) tạo sau khi đăng nhập qua
        // /api/v1/cvs, nơi có kiểm tra quyền sở hữu file
        if (hasCvData(req)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "CV data is not accepted at registration; create the CV after signing in");
        }
        return createWithKeycloak(req, false, false);
    }

    private UserResponse createWithKeycloak(RegisterUserRequest req, boolean temporaryPassword, boolean hrVerified) {
        validateRegistration(req);
        String keycloakRole = switch (req.getRole()) {
            case USER -> "USER";
            case HR -> hrVerified ? "HR" : null;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role must be HR or USER");
        };
        String keycloakUserId;
        try {
            keycloakUserId = keycloakAdminClient.createUser(
                    req.getUserName().trim(), req.getEmail().trim(), req.getFullName(), req.getPassword(),
                    temporaryPassword, keycloakRole);
        } catch (RestClientResponseException ex) {
            throw keycloakError(ex);
        } catch (RuntimeException ex) {
            log.error("Không gọi được Keycloak khi tạo user {}", req.getUserName(), ex);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to create user in Keycloak", ex);
        }

        try {
            UUID userId = UUID.fromString(keycloakUserId);
            return toResponse(createUser(req, userId, hrVerified));
        } catch (RuntimeException ex) {
            try {
                keycloakAdminClient.deleteUser(keycloakUserId);
            } catch (Exception ignored) {
                // Keep the original registration error; reconciliation can remove the orphan later.
            }
            throw ex;
        }
    }

    /**
     * Keycloak trả 409 khi trùng username / email, 400 khi vi phạm passwordPolicy hoặc dữ liệu sai.
     * Trước đây mọi lỗi thành 502 "Unable to create user in Keycloak" và không có log.
     */
    private ResponseStatusException keycloakError(RestClientResponseException ex) {
        String body = ex.getResponseBodyAsString();
        int code = ex.getStatusCode().value();
        log.warn("Keycloak từ chối tạo user: HTTP {} {}", code, body);
        if (code == 409) {
            return new ResponseStatusException(HttpStatus.CONFLICT, "Username or email already exists");
        }
        if (code == 400) {
            String message = body.contains("invalidPassword")
                    ? "Password does not meet the policy (8-128 characters, letters and digits, not the username or email)"
                    : "Invalid user data";
            return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        }
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to create user in Keycloak", ex);
    }

    private void validateRegistration(RegisterUserRequest req) {
        validate(req);
        if (req.getEmail() == null || req.getEmail().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email is required");
        }
        if (userRepository.existsByEmailIgnoreCase(req.getEmail().trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }
        if (req.getPassword() == null || req.getPassword().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is required");
        }
    }

    private User createUser(CreateUserRequest req, UUID userId, boolean hrVerified) {
        validate(req);

        User user = new User();
        user.setId(userId);
        user.setUserName(req.getUserName().trim());
        user.setEmail(req.getEmail().trim());
        user.setFullName(req.getFullName());
        user.setDob(req.getDob());
        user.setGender(req.getGender() == null ? Gender.NOINFO : req.getGender());
        user.setRole(req.getRole());
        user.setActive(true);
        user.setDeleted(false);
        // saveAndFlush: lỗi ràng buộc phải xảy ra ngay ở đây (trong khối xóa bù user trên Keycloak),
        // không phải lúc commit sau khi đã ra khỏi khối đó
        user = userRepository.saveAndFlush(user);

        switch (req.getRole()) {
            case HR -> createHRProfile(user.getId(), req, hrVerified);
            case USER -> {
                if (hasCvData(req)) {
                    createCVProfile(user.getId(), req);
                }
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role not allowed");
        }
        return user;
    }

    private void validate(CreateUserRequest req) {
        if (req.getRole() != UserRole.HR && req.getRole() != UserRole.USER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role must be HR or USER");
        }
        if (userRepository.existsByUserName(req.getUserName().trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already exists");
        }
        if (req.getRole() == UserRole.HR) {
            if (req.getSkills() != null && !req.getSkills().isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "HR cannot have skills");
            }
        } else if (req.getCompanyId() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "companyId is only for HR");
        }
    }

    private void createHRProfile(UUID userId, CreateUserRequest req, boolean verified) {
        HRProfile hr = new HRProfile();
        hr.setUserId(userId);
        hr.setCompanyId(req.getCompanyId());
        hr.setVerified(verified);
        hrProfileRepository.saveAndFlush(hr);
    }

    private void createCVProfile(UUID userId, CreateUserRequest req) {
        CVProfile profile = new CVProfile();
        profile.setUserId(userId);
        profile.setPositionId(req.getPositionId());
        if (req.getWorkLocationId() != null
                && !locationRepository.findById(req.getWorkLocationId())
                        .map(location -> location.isActive())
                        .orElse(false)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Work location not found or inactive");
        }
        profile.setWorkLocationId(req.getWorkLocationId());
        // Tài khoản vừa tạo chưa thể có file: không cho gắn file của người khác vào hồ sơ mới
        if (req.getImageAttachmentId() != null || req.getCvAttachmentId() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Attachments must be uploaded by the user after the account is created");
        }
        profile.setSummary(req.getSummary());
        profile.setEduLevel(req.getEduLevel());
        profile.setEducation(req.getEducation());

        Map<Long, Skill> skillById = new LinkedHashMap<>();
        Map<Long, Integer> yearsBySkillId = new HashMap<>();

        List<CVSkillRequest> items = req.getSkills() == null ? List.of() : req.getSkills();
        for (CVSkillRequest item : items) {
            Skill skill = resolveSkill(item, userId);
            skillById.putIfAbsent(skill.getId(), skill);
            yearsBySkillId.merge(skill.getId(), item.getYearsOfExperience(), Math::max);
        }
        skillById.forEach((id, skill) -> profile.addSkill(skill, yearsBySkillId.get(id)));

        CVProfile saved = cvProfileRepository.saveAndFlush(profile);
        eventPublisher.publish(CVProfileEventType.CREATED, userId,
                cvEventMapper.toEventData(toCVResponse(saved)));
    }

    private CVDetailResponse toCVResponse(CVProfile profile) {
        CVDetailResponse response = new CVDetailResponse();
        response.setUserId(profile.getUserId());
        response.setPositionId(profile.getPositionId());
        response.setWorkLocationId(profile.getWorkLocationId());
        response.setLocationId(profile.getLocationId());
        response.setSearchable(profile.isSearchable());
        response.setImageAttachmentId(profile.getImageAttachmentId());
        response.setCvAttachmentId(profile.getCvAttachmentId());
        response.setSummary(profile.getSummary());
        response.setEduLevel(profile.getEduLevel());
        response.setEducation(profile.getEducation());
        response.setSkills(profile.getSkills().stream()
                .map(item -> new CVSkillResponse(item.getSkill().getId(), item.getSkill().getTitle(),
                        item.getYearsOfExperience()))
                .toList());
        return response;
    }

    private boolean hasCvData(CreateUserRequest req) {
        return req.getPositionId() != null
                || req.getWorkLocationId() != null
                || req.getImageAttachmentId() != null
                || req.getCvAttachmentId() != null
                || req.getSummary() != null
                || req.getEduLevel() != null
                || req.getEducation() != null
                || (req.getSkills() != null && !req.getSkills().isEmpty());
    }

    private Skill resolveSkill(CVSkillRequest item, UUID userId) {
        if (item.getSkillId() != null) {
            return skillRepository.findById(item.getSkillId())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND, "Skill not found: " + item.getSkillId()));
        }

        String title = item.getSkill();
        if (title == null || title.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Each skill requires either skillId or skill");
        }

        String normalizedTitle = title.trim().toLowerCase();
        return skillRepository.findByNormalizedTitle(normalizedTitle)
                .orElseGet(() -> createPendingSkill(title.trim(), normalizedTitle, userId));
    }

    private Skill createPendingSkill(String title, String normalizedTitle, UUID userId) {
        Skill skill = new Skill();
        skill.setTitle(title);
        skill.setNormalizedTitle(normalizedTitle);
        skill.setStatus(SkillStatus.PENDING);
        skill.setCreatedBy(userId);
        return skillRepository.save(skill);
    }

    /**
     * Thông tin người đang đăng nhập. Tài khoản có trên Keycloak mà chưa có trong user_db (vd admin seed
     * từ realm import) thì được tạo từ claim của token ở lần gọi đầu.
     */
    @Override
    @Transactional
    public UserContextResponse getContext(Jwt jwt) {
        UUID userId;
        try {
            userId = UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "JWT subject must be a UUID", ex);
        }
        User user = userRepository.findById(userId).orElseGet(() -> provisionFromToken(userId, jwt));
        HRProfile hr = hrProfileRepository.findById(userId).orElse(null);
        return new UserContextResponse(user.getId(), user.getRole(), hr == null ? null : hr.getCompanyId(),
                user.isActive() && !user.isDeleted(), hr == null ? null : hr.isVerified());
    }

    private User provisionFromToken(UUID userId, Jwt jwt) {
        UserRole role = roleFromToken(jwt);
        if (role == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }
        String username = firstNonBlank(jwt.getClaimAsString("preferred_username"), userId.toString());
        if (userRepository.existsByUserName(username)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already used by another account");
        }
        User user = new User();
        user.setId(userId);
        user.setUserName(username);
        user.setEmail(firstNonBlank(jwt.getClaimAsString("email"), username));
        user.setFullName(jwt.getClaimAsString("name"));
        user.setRole(role);
        user.setActive(true);
        user.setDeleted(false);
        log.info("Tạo user {} ({}) trong user_db từ token Keycloak", username, role);
        user = userRepository.save(user);
        if (role == UserRole.HR) {
            // Có role HR trên Keycloak nghĩa là đã được cấp quyền
            HRProfile hr = new HRProfile();
            hr.setUserId(userId);
            hr.setVerified(true);
            hrProfileRepository.save(hr);
        }
        return user;
    }

    static UserRole roleFromToken(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        Object roles = realmAccess == null ? null : realmAccess.get("roles");
        if (!(roles instanceof java.util.Collection<?> list)) {
            return null;
        }
        for (UserRole role : List.of(UserRole.ADMIN, UserRole.HR, UserRole.USER)) {
            if (list.contains(role.name())) {
                return role;
            }
        }
        return null;
    }

    private static String firstNonBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> getPendingHr() {
        return hrProfileRepository.findByVerifiedFalse().stream()
                .map(hr -> userRepository.findById(hr.getUserId()).orElse(null))
                .filter(user -> user != null && user.isActive() && !user.isDeleted())
                .map(this::toResponse)
                .toList();
    }

    /** ADMIN duyệt HR: gán role HR trên Keycloak. HR cần đăng nhập lại (hoặc refresh token) để có quyền mới. */
    @Override
    @Transactional
    public UserResponse approveHr(UUID userId) {
        HRProfile hr = pendingHr(userId);
        try {
            keycloakAdminClient.assignRealmRole(userId.toString(), "HR");
        } catch (RestClientResponseException ex) {
            log.warn("Keycloak từ chối gán role HR cho {}: HTTP {} {}", userId, ex.getStatusCode().value(),
                    ex.getResponseBodyAsString());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to assign HR role in Keycloak", ex);
        }
        hr.setVerified(true);
        hrProfileRepository.save(hr);
        log.info("ADMIN đã duyệt HR {}", userId);
        return toResponse(userRepository.findById(userId).orElseThrow());
    }

    /** ADMIN từ chối HR: khóa tài khoản trên Keycloak và đánh dấu không hoạt động. */
    @Override
    @Transactional
    public UserResponse rejectHr(UUID userId) {
        pendingHr(userId);
        User user = userRepository.findById(userId).orElseThrow();
        try {
            keycloakAdminClient.setEnabled(userId.toString(), false);
        } catch (RestClientResponseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to disable user in Keycloak", ex);
        }
        user.setActive(false);
        userRepository.save(user);
        try {
            // Hủy phiên đăng nhập: không lấy được access token mới. Token đang có thì user-cv chặn ngay
            // (ActiveAccountFilter), service khác chặn khi token hết hạn (tối đa vài phút)
            keycloakAdminClient.logout(userId.toString());
        } catch (RuntimeException ex) {
            log.warn("Không hủy được phiên Keycloak của HR {} (tài khoản vẫn đã bị khóa): {}", userId, ex.getMessage());
        }
        log.info("ADMIN đã từ chối HR {}", userId);
        return toResponse(user);
    }

    private HRProfile pendingHr(UUID userId) {
        HRProfile hr = hrProfileRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "HR not found"));
        if (hr.isVerified()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "HR is already approved");
        }
        // Đã bị từ chối (khóa) thì không duyệt đè được: trước đây ra trạng thái nửa vời
        // (hrVerified = true, có role HR nhưng active = false)
        boolean disabled = userRepository.findById(userId)
                .map(user -> !user.isActive() || user.isDeleted())
                .orElse(true);
        if (disabled) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "HR account has been rejected or disabled");
        }
        return hr;
    }

    private UserResponse toResponse(User user) {
        UserResponse response = userMapper.toResponse(user);
        hrProfileRepository.findById(user.getId()).ifPresent(hr -> {
            response.setCompanyId(hr.getCompanyId());
            response.setHrVerified(hr.isVerified());
        });
        return response;
    }
}
