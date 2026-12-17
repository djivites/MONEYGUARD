package com.moneyguard.categories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, Long> {

	Optional<Category> findByNameIgnoreCase(String name);

	List<Category> findByParentIsNull();

	/** Top-level categories in seeding order (Food, Transport, ...). */
	List<Category> findByParentIsNullOrderByIdAsc();

	List<Category> findByParent_IdOrderByIdAsc(Long parentId);
}
