package com.tasktracker.security;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppProfileRepository extends JpaRepository<AppProfile, Long> {
    Optional<AppProfile> findByCode(String code);

    boolean existsByCode(String code);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    List<AppProfile> findAllByOrderByNameAsc();
}
