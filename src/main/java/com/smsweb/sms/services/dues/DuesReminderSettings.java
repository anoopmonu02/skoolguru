package com.smsweb.sms.services.dues;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** NEW (fee dues reminder). One school's settings, with safe defaults. Read by DuesReminderSettingsService. */
public class DuesReminderSettings {

    private Long schoolId;
    private boolean on;
    private LocalTime sendTime = LocalTime.of(10, 0);
    private int daysBefore = 3;
    private boolean onDueDate = true;
    private int repeatEveryDays = 7;
    private int maxAfter = 4;
    private BigDecimal minAmount = BigDecimal.ONE;
    private String language = DuesTexts.LANG_EN;
    private boolean thanksOn = true;
    private boolean summaryOn = true;
    private List<String> summaryRecipients = new ArrayList<>();

    public Long getSchoolId() { return schoolId; }
    public void setSchoolId(Long v) { schoolId = v; }
    public boolean isOn() { return on; }
    public void setOn(boolean v) { on = v; }
    public LocalTime getSendTime() { return sendTime; }
    public void setSendTime(LocalTime v) { sendTime = v; }
    public int getDaysBefore() { return daysBefore; }
    public void setDaysBefore(int v) { daysBefore = v; }
    public boolean isOnDueDate() { return onDueDate; }
    public void setOnDueDate(boolean v) { onDueDate = v; }
    public int getRepeatEveryDays() { return repeatEveryDays; }
    public void setRepeatEveryDays(int v) { repeatEveryDays = v; }
    public int getMaxAfter() { return maxAfter; }
    public void setMaxAfter(int v) { maxAfter = v; }
    public BigDecimal getMinAmount() { return minAmount; }
    public void setMinAmount(BigDecimal v) { minAmount = v; }
    public String getLanguage() { return language; }
    public void setLanguage(String v) { language = v; }
    public boolean isThanksOn() { return thanksOn; }
    public void setThanksOn(boolean v) { thanksOn = v; }
    public boolean isSummaryOn() { return summaryOn; }
    public void setSummaryOn(boolean v) { summaryOn = v; }
    public List<String> getSummaryRecipients() { return summaryRecipients; }
    public void setSummaryRecipients(List<String> v) { summaryRecipients = v; }
}
