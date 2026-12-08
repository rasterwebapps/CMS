package com.cms.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cms.model.MiscCollectionCategory;

public interface MiscCollectionCategoryRepository extends JpaRepository<MiscCollectionCategory, Long> {

    List<MiscCollectionCategory> findAllByOrderByDisplayOrderAscNameAsc();

    List<MiscCollectionCategory> findByActiveTrueOrderByDisplayOrderAscNameAsc();

    Optional<MiscCollectionCategory> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);
}
