package com.smsweb.sms.services.fees;

import com.smsweb.sms.models.fees.ReceiptSequence;
import com.smsweb.sms.repositories.fees.ReceiptSequenceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Year;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ReceiptNumberServiceTest {

    private final int year = Year.now().getValue();

    private PlatformTransactionManager txManager() {
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        TransactionStatus status = new SimpleTransactionStatus();
        when(tx.getTransaction(any())).thenReturn(status);
        return tx;
    }

    @Test
    void incrementsTheLockedCounterAndKeepsTheFormat() {
        ReceiptSequenceRepository repo = mock(ReceiptSequenceRepository.class);
        ReceiptSequence seq = new ReceiptSequence("UA", 153, year);
        when(repo.findForUpdate("UA", year)).thenReturn(Optional.of(seq));
        ReceiptNumberService service = new ReceiptNumberService(repo, txManager());

        assertEquals("UA/" + year + "/154", service.next("UA"));
        assertEquals("UA/" + year + "/155", service.next("UA"));
        verify(repo, never()).saveAndFlush(any());
    }

    @Test
    void createsTheCounterForANewBranchOrYear() {
        ReceiptSequenceRepository repo = mock(ReceiptSequenceRepository.class);
        ReceiptSequence created = new ReceiptSequence("NB", 0, year);
        when(repo.findForUpdate("NB", year)).thenReturn(Optional.empty(), Optional.of(created));
        when(repo.findByBranchCodeAndYear("NB", year)).thenReturn(Optional.empty());
        ReceiptNumberService service = new ReceiptNumberService(repo, txManager());

        assertEquals("NB/" + year + "/1", service.next("NB"));
        verify(repo).saveAndFlush(any(ReceiptSequence.class));
    }
}
