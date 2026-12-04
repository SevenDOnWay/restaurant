package org.example.backend.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
	Optional<User> findByEmail(String email);
	boolean existsByEmail(String email);
	boolean existsByUsername(String username);

	/** Active users holding the given role; used to protect the last ADMIN. */
	@Query("SELECT COUNT(u) FROM User u WHERE u.role.name = :roleName AND u.isActive = true")
	long countActiveByRoleName(String roleName);
}
