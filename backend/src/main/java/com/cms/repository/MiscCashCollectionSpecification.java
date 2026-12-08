package com.cms.repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import com.cms.model.MiscCashCollection;
import com.cms.model.enums.MiscCollectionEntryStatus;
import com.cms.model.enums.MiscCollectionPaymentMode;
import com.cms.model.enums.MiscCollectionSourceType;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

public final class MiscCashCollectionSpecification {

    private MiscCashCollectionSpecification() {}

    public static Specification<MiscCashCollection> withFilters(
            Long categoryId,
            MiscCollectionSourceType sourceType,
            MiscCollectionEntryStatus entryStatus,
            MiscCollectionPaymentMode paymentMode,
            String settlementStatus,
            LocalDate fromDate,
            LocalDate toDate,
            Long collectorUserId,
            String search) {
        return (root, query, cb) -> {
            if (query != null && Long.class != query.getResultType() && long.class != query.getResultType()) {
                root.fetch("category", JoinType.LEFT);
            }
            List<Predicate> predicates = new ArrayList<>();

            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (sourceType != null) {
                predicates.add(cb.equal(root.get("sourceType"), sourceType));
            }
            if (entryStatus != null) {
                predicates.add(cb.equal(root.get("entryStatus"), entryStatus));
            }
            if (paymentMode != null) {
                predicates.add(cb.equal(root.get("paymentMode"), paymentMode));
            }
            if (settlementStatus != null && !settlementStatus.isBlank()) {
                predicates.add(cb.equal(root.get("settlementStatus"), settlementStatus.trim()));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("paymentDate"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("paymentDate"), toDate));
            }
            if (collectorUserId != null) {
                predicates.add(cb.equal(root.get("collectedByUserId"), collectorUserId));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                    cb.like(cb.lower(root.get("referenceNumber")), pattern),
                    cb.like(cb.lower(root.get("payerName")), pattern),
                    cb.like(cb.lower(cb.coalesce(root.get("payerIdentifier"), "")), pattern),
                    cb.like(cb.lower(cb.coalesce(root.get("itemDescription"), "")), pattern),
                    cb.like(cb.lower(cb.coalesce(root.get("buyerName"), "")), pattern),
                    cb.like(cb.lower(cb.coalesce(root.get("transactionReference"), "")), pattern),
                    cb.like(cb.lower(cb.coalesce(root.get("remarks"), "")), pattern),
                    cb.like(cb.lower(cb.coalesce(root.get("collectedByName"), "")), pattern)
                ));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
