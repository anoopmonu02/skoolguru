package com.smsweb.sms.services.fees;

import com.smsweb.sms.models.fees.ReceiptSequence;
import com.smsweb.sms.repositories.fees.ReceiptSequenceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Year;

/**
 * The ONE place that hands out receipt numbers (fee submission and balance payment), Dec 2026.
 *
 * Before: each service read the counter, added 1 and saved it with no lock, so two receipts saved
 * at the same moment could get the same number, and two counter rows for one branch/year could be
 * created, after which every receipt of that branch failed.
 *
 * Now: the counter row is locked (SELECT ... FOR UPDATE) inside the caller's transaction, so
 * concurrent saves for the same branch wait for each other (milliseconds) and always get different
 * numbers. A missing row is created in its own short transaction; if two requests create it at the
 * same moment, the database's unique rule on (branch_code, year) (Flyway V13) lets one win and the
 * other simply uses it. Format and yearly reset are unchanged: PREFIX/YEAR/N.
 */
@Service
public class ReceiptNumberService {

    private static final Logger log = LoggerFactory.getLogger(ReceiptNumberService.class);

    private final ReceiptSequenceRepository repository;
    private final TransactionTemplate newTransaction;

    public ReceiptNumberService(ReceiptSequenceRepository repository, PlatformTransactionManager txManager) {
        this.repository = repository;
        this.newTransaction = new TransactionTemplate(txManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Next receipt number for this prefix, e.g. "UA/2026/154". Joins the caller's transaction. */
    @Transactional
    public String next(String prefix) {
        int year = Year.now().getValue(); // same clock as before
        ReceiptSequence sequence = repository.findForUpdate(prefix, year).orElse(null);
        if (sequence == null) {
            createIfMissing(prefix, year);
            sequence = repository.findForUpdate(prefix, year)
                    .orElseThrow(() -> new IllegalStateException("Receipt counter could not be created for " + prefix + "/" + year));
        }
        int next = sequence.getCurrentValue() + 1;
        sequence.setCurrentValue(next);
        repository.save(sequence);
        return String.format("%s/%d/%d", prefix, year, next);
    }

    private void createIfMissing(String prefix, int year) {
        try {
            newTransaction.executeWithoutResult(status -> {
                if (repository.findByBranchCodeAndYear(prefix, year).isEmpty()) {
                    repository.saveAndFlush(new ReceiptSequence(prefix, 0, year));
                    log.info("Receipt counter created for {}/{}", prefix, year);
                }
            });
        } catch (DataIntegrityViolationException e) {
            log.debug("Receipt counter for {}/{} was created by a parallel request", prefix, year);
        }
    }
}
