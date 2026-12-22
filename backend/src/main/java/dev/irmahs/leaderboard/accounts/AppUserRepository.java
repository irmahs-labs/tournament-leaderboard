package dev.irmahs.leaderboard.accounts;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByGoogleSub(String googleSub);

    /**
     * The signed-in person's account.
     *
     * @throws ResponseStatusException 401 when it no longer exists
     */
    default AppUser require(String googleSub) {
        return findByGoogleSub(googleSub)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in again"));
    }
}
