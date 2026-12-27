package es.udc.fic.fictionary.user;

import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Carga al usuario bloqueándolo hasta el fin de la transacción. Se usa al recalcular sus
     * Critic Points, para que dos valoraciones simultáneas a recomendaciones distintas del mismo
     * curador no calculen el total a la vez y se pisen.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    Optional<User> findByUsernameIgnoreCase(String username);

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);

    /** Ranking público: solo usuarios reales. */
    List<User> findBySimulatedFalseOrderByCriticPointsDesc(Pageable pageable);

    /** Buscador de usuarios: solo usuarios reales. */
    List<User> findByUsernameContainingIgnoreCaseAndSimulatedFalseOrderByCriticPointsDescUsernameAsc(
            String username, Pageable pageable);
}
