package com.smsweb.sms.repositories.fees;

import com.smsweb.sms.models.fees.ReceiptSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ReceiptSequenceRepository extends JpaRepository<ReceiptSequence, Long> {
    Optional<ReceiptSequence> findByBranchCodeAndYear(String branchCode, Integer year);

    /**
     * Reads the counter row and LOCKS it (SELECT ... FOR UPDATE) until the caller's transaction ends,
     * so two receipts saved at the same moment can never get the same number. Used only by
     * ReceiptNumberService.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ReceiptSequence r WHERE r.branchCode = :branchCode AND r.year = :year")
    Optional<ReceiptSequence> findForUpdate(@Param("branchCode") String branchCode, @Param("year") Integer year);
}
