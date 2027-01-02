package com.scholarar.roombooking.user;

import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.common.web.PageResponse;
import com.scholarar.roombooking.user.dto.ChangePasswordRequest;
import com.scholarar.roombooking.user.dto.CreateUserRequest;
import com.scholarar.roombooking.user.dto.ResetPasswordRequest;
import com.scholarar.roombooking.user.dto.UpdateUserRequest;
import com.scholarar.roombooking.user.dto.UserResponse;

@Service
@Transactional
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final EmailProperties emails;
    private final int minPasswordLength;

    // Same minimum as the first admin (A23, A42)
    public UserService(UserRepository users, PasswordEncoder passwordEncoder, FirstAdminProperties settings,
                       EmailProperties emails) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.emails = emails;
        this.minPasswordLength = settings.minPasswordLength();
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> list(Boolean active, Pageable pageable) {
        var page = active == null ? users.findByPending(false, pageable)
                : users.findByActiveAndPendingFalse(active, pageable);
        return PageResponse.from(page.map(UserResponse::from));
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> waiting(Pageable pageable) {
        return PageResponse.from(users.findByPending(true, pageable).map(UserResponse::from));
    }

    // Only a waiting account can be deleted: it has no bookings yet (A78)
    public void reject(Long id) {
        if (users.deleteWaiting(id) == 0) {
            throw new ApiException(ErrorCode.USER_NOT_WAITING,
                    findUser(id).getFullName() + " is not waiting for approval.");
        }
    }

    public UserResponse create(CreateUserRequest request) {
        checkPassword(request.password());
        String email = User.normalizeEmail(request.email());
        emails.check(email);
        if (users.existsByEmail(email)) {
            throw new ApiException(ErrorCode.EMAIL_TAKEN, "A user with email " + email + " already exists.");
        }
        User user = new User(request.fullName().strip(), email, passwordEncoder.encode(request.password()),
                request.role());
        return UserResponse.from(users.saveAndFlush(user));
    }

    public UserResponse update(Long id, UpdateUserRequest request) {
        User user = findUser(id);
        Role newRole = request.role() != null ? request.role() : user.getRole();
        boolean newActive = request.active() != null ? request.active() : user.isActive();
        checkNotLastAdmin(user, newRole, newActive);

        if (request.fullName() != null) {
            user.setFullName(request.fullName().strip());
        }
        user.setRole(newRole);
        user.setActive(newActive);
        return UserResponse.from(users.saveAndFlush(user));
    }

    public void resetPassword(Long id, ResetPasswordRequest request) {
        User user = findUser(id);
        checkPassword(request.password());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
    }

    @Transactional(readOnly = true)
    public UserResponse me(Long userId) {
        return UserResponse.from(findUser(userId));
    }

    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = findUser(userId);
        // 400, not 401: the page treats a 401 as "logged out" (A60)
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(ErrorCode.WRONG_PASSWORD, "Your current password is wrong.");
        }
        checkPassword(request.newPassword());
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
    }

    // A43: refuse a change that would leave no active ADMIN
    private void checkNotLastAdmin(User user, Role newRole, boolean newActive) {
        boolean isAdminNow = user.getRole() == Role.ADMIN && user.isActive();
        boolean staysAdmin = newRole == Role.ADMIN && newActive;
        if (!isAdminNow || staysAdmin) {
            return;
        }
        if (users.countByRoleAndActiveTrue(Role.ADMIN) <= 1) {
            throw new ApiException(ErrorCode.LAST_ADMIN,
                    user.getFullName() + " is the last active admin. Make someone else an admin first.");
        }
    }

    private void checkPassword(String password) {
        PasswordRules.check(password, minPasswordLength);
    }

    private User findUser(Long id) {
        return users.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "User " + id + " does not exist."));
    }
}
