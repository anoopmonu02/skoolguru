package com.smsweb.sms.services.dues;

import com.smsweb.sms.models.admin.SystemConfig;
import com.smsweb.sms.repositories.admin.SystemConfigRepository;
import com.smsweb.sms.services.automation.AutomationScheduleUtil;
import com.smsweb.sms.services.automation.AutomationSettingsService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * NEW (fee dues reminder). Once a minute: for every school that switched the reminder on, when its send time has
 * come and today's run is not done yet, run it on a background thread (the class-by-class dues calculation can take
 * a while and must never hold up the other scheduled jobs). Done marks live in system_config
 * (AUTO_DONE_FEE_DUES_<schoolId>), so a restart never sends twice; a failed run is retried up to 3 times,
 * 10 minutes apart, then left for tomorrow.
 */
@Component
public class DuesReminderJobRunner {

    private static final Logger log = LoggerFactory.getLogger(DuesReminderJobRunner.class);
    private static final int MAX_ATTEMPTS = 3;
    private static final long RETRY_GAP_MILLIS = 10L * 60 * 1000;

    private final SystemConfigRepository systemConfigRepository;
    private final AutomationSettingsService automationSettings;
    private final DuesReminderService reminderService;
    private final Map<String, long[]> attempts = new ConcurrentHashMap<>();
    private final Set<Long> running = ConcurrentHashMap.newKeySet();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "fee-dues-reminder");
        t.setDaemon(true);
        return t;
    });

    public DuesReminderJobRunner(SystemConfigRepository systemConfigRepository, AutomationSettingsService automationSettings,
                                 DuesReminderService reminderService) {
        this.systemConfigRepository = systemConfigRepository;
        this.automationSettings = automationSettings;
        this.reminderService = reminderService;
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }

    @Scheduled(cron = "30 * * * * *")
    public void tick() {
        try {
            runTick(LocalDateTime.now());
        } catch (Exception e) {
            log.error("Fee dues tick failed", e);
        }
    }

    void runTick(LocalDateTime now) {
        Map<String, String> cfg = new HashMap<>();
        for (SystemConfig c : systemConfigRepository.findAll()) {
            cfg.put(c.getConfigName(), c.getConfigValue());
        }
        LocalDate today = now.toLocalDate();
        for (Long schoolId : enabledSchools(cfg)) {
            DuesReminderSettings s = DuesReminderSettingsService.fromConfig(cfg, schoolId);
            if (!s.isOn()
                    || !AutomationScheduleUtil.isDueNow(now, s.getSendTime(), 0, AutomationScheduleUtil.GRACE_MINUTES)
                    || automationSettings.isDone(cfg, DuesReminderSettingsService.JOB, schoolId, today)
                    || running.contains(schoolId)
                    || !allowAttempt(schoolId + "_" + today)) {
                continue;
            }
            running.add(schoolId);
            executor.submit(() -> {
                try {
                    reminderService.run(schoolId, today, DuesReminderService.Mode.SCHEDULED, null);
                    automationSettings.markDone(DuesReminderSettingsService.JOB, schoolId, today);
                } catch (Exception e) {
                    log.error("Fee dues reminder failed for school {} (will retry later today)", schoolId, e);
                } finally {
                    running.remove(schoolId);
                }
            });
        }
    }

    private boolean allowAttempt(String key) {
        long nowMillis = System.currentTimeMillis();
        long[] st = attempts.computeIfAbsent(key, k -> new long[]{0, 0});
        synchronized (st) {
            if (st[0] >= MAX_ATTEMPTS || (st[0] > 0 && nowMillis - st[1] < RETRY_GAP_MILLIS)) return false;
            st[0]++;
            st[1] = nowMillis;
            return true;
        }
    }

    static Set<Long> enabledSchools(Map<String, String> cfg) {
        Set<Long> ids = new LinkedHashSet<>();
        for (Map.Entry<String, String> e : cfg.entrySet()) {
            String k = e.getKey();
            if (k == null || !k.startsWith(DuesReminderSettingsService.K_ON) || !"true".equalsIgnoreCase(e.getValue())) continue;
            String rest = k.substring(DuesReminderSettingsService.K_ON.length());
            try {
                ids.add(Long.parseLong(rest));   // DUES_ON_DUE_DATE_<id> fails here and is skipped
            } catch (NumberFormatException ignored) {
                // another DUES_ON_* key
            }
        }
        return ids;
    }
}
