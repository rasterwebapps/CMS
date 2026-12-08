package com.cms.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cms.model.CashBankDeposit;

public interface CashBankDepositRepository extends JpaRepository<CashBankDeposit, Long> {
    Optional<CashBankDeposit> findByDepositNumber(String depositNumber);
    List<CashBankDeposit> findAllByOrderByDepositDateDescIdDesc();
}
