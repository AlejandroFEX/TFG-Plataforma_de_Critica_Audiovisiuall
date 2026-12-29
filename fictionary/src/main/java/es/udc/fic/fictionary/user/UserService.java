package es.udc.fic.fictionary.user;

import es.udc.fic.fictionary.common.NotFoundException;
import es.udc.fic.fictionary.common.ConflictException;

import es.udc.fic.fictionary.common.ForbiddenOperationException;
import es.udc.fic.fictionary.recommendation.RecommendationService;
import es.udc.fic.fictionary.security.JwtTokenProvider;
import es.udc.fic.fictionary.user.dto.UserProfileResponse;
import es.udc.fic.fictionary.user.dto.RankingEntryResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.PageRequest;

import java.util.List;

@Service
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
private final AvatarStorageService avatarStorageService;
private final RecommendationService recommendationService;

public UserService(UserRepository userRepository,
                   PasswordEncoder passwordEncoder,
                   JwtTokenProvider jwtTokenProvider,
                   AvatarStorageService avatarStorageService,
                   RecommendationService recommendationService) {
    this.recommendationService = recommendationService;
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
    this.jwtTokenProvider = jwtTokenProvider;
    this.avatarStorageService = avatarStorageService;
}

    public User register(String username, String email, String rawPassword) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("El email ya está registrado: " + email);
        }
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new ConflictException("El username ya está en uso: " + username);
        }
        User user = new User(username, email, passwordEncoder.encode(rawPassword));
        return userRepository.save(user);
    }

    /** Inicia sesión con el correo o con el nombre de usuario y devuelve el token. */
    public String login(String identifier, String rawPassword) {
        return tokenFor(authenticate(identifier, rawPassword));
    }

    /**
     * Comprueba las credenciales. Si el identificador contiene '@' se busca primero por correo
     * (y, si no existe, por nombre de usuario) y si no por nombre de usuario; el mensaje de
     * error es el mismo en todos los casos para no revelar qué cuentas existen.
     */
    @Transactional(readOnly = true)
    public User authenticate(String identifier, String rawPassword) {
        String id = identifier == null ? "" : identifier.trim();
        java.util.Optional<User> found = id.contains("@")
                ? userRepository.findByEmailIgnoreCase(id)
                        .or(() -> userRepository.findByUsernameIgnoreCase(id))
                : userRepository.findByUsernameIgnoreCase(id);
        User user = found.orElseThrow(() -> new BadCredentialsException("Credenciales incorrectas"));
        if (user.isSimulated()
                || !passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            throw new BadCredentialsException("Credenciales incorrectas");
        }
        return user;
    }

    public String tokenFor(User user) {
        return jwtTokenProvider.generateToken(user.getId(), user.getEmail());
    }

    /** Cambia la contraseña tras comprobar la actual. */
    public void changePassword(Long userId, String currentPassword, String newPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + userId));
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new ForbiddenOperationException("La contraseña actual no es correcta");
        }
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new ConflictException("La nueva contraseña debe ser distinta de la actual");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    /**
     * Elimina la cuenta tras confirmar la contraseña. Primero retira las valoraciones que el
     * usuario puso a otros (para que sus contribuciones y los CP de esos curadores queden
     * correctos) y después borra al usuario; sus recomendaciones, seguimientos y preferencias
     * desaparecen en cascada en la base de datos.
     */
    public void deleteAccount(Long userId, String password) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + userId));
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new ForbiddenOperationException("La contraseña no es correcta");
        }
        recommendationService.withdrawRatingsOf(userId);
        String avatar = user.getAvatarUrl();
        userRepository.delete(user);
        userRepository.flush();
        if (avatar != null) {
            avatarStorageService.delete(avatar);
        }
    }

    @Transactional(readOnly = true)
    public User getProfile(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + userId));
    }

    @Transactional(readOnly = true)
    public User getProfileByEmail(String email) {   
    return userRepository.findByEmailIgnoreCase(email)
            .orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + email));
}

    public String getUserIdFromToken(String token) {
    return String.valueOf(jwtTokenProvider.getUserIdFromToken(token));
}

@Transactional(readOnly = true)
public List<RankingEntryResponse> getRanking(int page, int size) {
    return userRepository
            .findBySimulatedFalseOrderByCriticPointsDesc(PageRequest.of(page, size))
            .stream()
            .map(u -> new RankingEntryResponse(
                    u.getId(), u.getUsername(), u.getBio(),
                    u.getAvatarUrl(), u.getCriticPoints()))
            .toList();
}

public User uploadAvatar(Long userId, org.springframework.web.multipart.MultipartFile file) {
    User user = userRepository.findById(userId)
            .orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + userId));
    if (user.getAvatarUrl() != null) {
        avatarStorageService.delete(user.getAvatarUrl());
    }
    String url = avatarStorageService.store(file);
    user.setAvatarUrl(url);
    return userRepository.save(user);
}
public User updateProfile(Long userId, String bio) {
    User user = userRepository.findById(userId)
            .orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + userId));
    user.setBio(bio);
    return userRepository.save(user);
}

@Transactional(readOnly = true)
public List<RankingEntryResponse> searchUsers(String query, int page, int size) {
    String q = query == null ? "" : query.trim();
    if (q.length() < 2) {
        return List.of();
    }
    int safeSize = Math.min(Math.max(size, 1), 50);
    int safePage = Math.max(page, 0);
    return userRepository
            .findByUsernameContainingIgnoreCaseAndSimulatedFalseOrderByCriticPointsDescUsernameAsc(
                    q, PageRequest.of(safePage, safeSize))
            .stream()
            .map(u -> new RankingEntryResponse(
                    u.getId(), u.getUsername(), u.getBio(),
                    u.getAvatarUrl(), u.getCriticPoints()))
            .toList();
}
}