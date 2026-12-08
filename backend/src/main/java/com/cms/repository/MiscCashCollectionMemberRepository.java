package com.cms.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cms.model.MiscCashCollectionMember;

public interface MiscCashCollectionMemberRepository extends JpaRepository<MiscCashCollectionMember, Long> {

    List<MiscCashCollectionMember> findByCollectionIdOrderByIdAsc(Long collectionId);

    void deleteByCollectionId(Long collectionId);
}
