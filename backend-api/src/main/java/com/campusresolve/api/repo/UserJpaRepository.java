package com.campusresolve.api.repo;

import com.campusresolve.api.model.UserEntity;
import com.campusresolve.api.model.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserJpaRepository extends JpaRepository<UserEntity, String> {
    Optional<UserEntity> findByUserIdIgnoreCase(String userId);
    List<UserEntity> findByRoleOrderByFullNameAsc(UserRole role);
}
