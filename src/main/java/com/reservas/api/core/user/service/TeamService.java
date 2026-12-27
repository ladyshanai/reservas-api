package com.reservas.api.core.user.service;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.InvalidFieldException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.phone.PhoneFormat;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;
import com.reservas.api.core.user.service.AccountLinks.IssuedLink;

/**
 * Who works in the panel of the current company. Giving someone more access takes the password of the administrator:
 * an open session is not enough. Nobody changes their own account here, and an administrator always remains.
 */
@Service
public class TeamService {

    private static final Logger log = LoggerFactory.getLogger(TeamService.class);
    private static final String PHONE_TAKEN = "Ya hay una cuenta con ese teléfono en tu equipo.";

    private final UserRepository users;
    private final CompanyRepository companies;
    private final AccountLinks links;
    private final CurrentPassword currentPassword;
    private final PasswordEncoder passwordEncoder;
    private final PhoneFormat phoneFormat;
    private final TransactionOperations transaction;

    public TeamService(UserRepository users, CompanyRepository companies, AccountLinks links,
                       CurrentPassword currentPassword, PasswordEncoder passwordEncoder, PhoneFormat phoneFormat,
                       TransactionOperations transaction) {
        this.users = users;
        this.companies = companies;
        this.links = links;
        this.currentPassword = currentPassword;
        this.passwordEncoder = passwordEncoder;
        this.phoneFormat = phoneFormat;
        this.transaction = transaction;
    }

    @Transactional(readOnly = true)
    public List<User> all() {
        return users.findAllByOrderByActiveDescNameAsc();
    }

    public Invitation invite(NewMember member, @Nullable String password, AuthenticatedUser admin) {
        currentPassword.require(admin.userId(), password);
        String nobodyKnows = passwordEncoder.encode(UUID.randomUUID().toString());
        return oneAtATime(admin, () -> {
            String phone = phoneFormat.require(member.phone());
            if (users.findByPhone(phone).isPresent()) {
                throw new InvalidFieldException("phone", PHONE_TAKEN);
            }
            User invited = users.save(User.invited(member.name().strip(), phone, member.role(), nobodyKnows));
            log.info("Cuenta creada: empresa={}, usuario={}, rol={}, por={}", admin.companyId(), invited.getId(),
                    member.role(), admin.userId());
            return new Invitation(invited, links.issue(invited, admin.userId()));
        });
    }

    public User change(Long userId, MemberChange change, @Nullable String password, AuthenticatedUser admin) {
        if (change.givesAccess()) {
            currentPassword.require(admin.userId(), password);
        }
        return withOther(userId, admin, user -> {
            if (change.role() != null) {
                user.changeRole(change.role());
            }
            if (change.active() != null) {
                user.setActive(change.active());
            }
            if (!user.isActive()) {
                links.discard(userId);
            }
            if (!users.existsByRoleAndActiveTrueAndPasswordSetTrue(Role.ADMIN)) {
                throw new BusinessRuleException("Tiene que quedar al menos una persona que administre la empresa.");
            }
            log.info("Cuenta cambiada: empresa={}, usuario={}, rol={}, activa={}, por={}", admin.companyId(), userId,
                    user.getRole(), user.isActive(), admin.userId());
            return user;
        });
    }

    public IssuedLink newLink(Long userId, @Nullable String password, AuthenticatedUser admin) {
        currentPassword.require(admin.userId(), password);
        return withOther(userId, admin, user -> {
            if (!user.isActive()) {
                throw new BusinessRuleException("Esa cuenta está desactivada. Reactivala antes de darle un enlace.");
            }
            return links.issue(user, admin.userId());
        });
    }

    private <T> T withOther(Long userId, AuthenticatedUser admin, Function<User, T> action) {
        if (userId.equals(admin.userId())) {
            throw new BusinessRuleException("Tu propia cuenta la cambia otra persona que administre la empresa.");
        }
        return oneAtATime(admin, () -> action.apply(users.findById(userId)
                .orElseThrow(() -> new NotFoundException("Esa persona no está en tu equipo."))));
    }

    /** Two administrators who deactivate each other at the same moment: the second one waits, and sees the result. */
    private <T> T oneAtATime(AuthenticatedUser admin, Supplier<T> action) {
        return transaction.execute(status -> {
            companies.findByIdForUpdate(admin.companyId()).orElseThrow();
            return action.get();
        });
    }

    public record NewMember(String name, String phone, Role role) {
    }

    /** What is null stays as it is. */
    public record MemberChange(@Nullable Role role, @Nullable Boolean active) {

        /** Anything but a plain deactivation. */
        boolean givesAccess() {
            return role != null || !Boolean.FALSE.equals(active);
        }
    }

    public record Invitation(User member, IssuedLink link) {
    }
}
