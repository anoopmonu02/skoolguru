package com.smsweb.sms.repositories.fees;

import com.smsweb.sms.models.fees.FeeDuesMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FeeDuesMessageRepository extends JpaRepository<FeeDuesMessage, Long> {
    List<FeeDuesMessage> findAllBySchoolId(Long schoolId);
    Optional<FeeDuesMessage> findBySchoolIdAndKindAndLang(Long schoolId, String kind, String lang);
}
