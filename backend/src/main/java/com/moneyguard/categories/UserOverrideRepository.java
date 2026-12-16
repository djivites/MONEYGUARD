package com.moneyguard.categories;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserOverrideRepository extends JpaRepository<UserOverride, Long> {

	Optional<UserOverride> findByUser_IdAndMerchant(UUID userId, String merchant);
}
