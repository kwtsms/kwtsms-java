package com.kwtsms;

import java.util.Collections;
import java.util.List;

/**
 * Result of a single send() call.
 */
public final class SendResult {
    private final String result;
    private final String msgId;
    private final Integer numbers;
    // pointsCharged Integer->Double, keep decimal credits
    private final Double pointsCharged;
    private final Double balanceAfter;
    private final Long unixTimestamp;
    private final String code;
    private final String description;
    private final String action;
    private final List<InvalidEntry> invalid;
    private final boolean alreadySent;
    private final List<BatchError> errors;
    private final List<String> blockedNumbers;

    public SendResult(String result, String msgId, Integer numbers, Double pointsCharged,
                      Double balanceAfter, Long unixTimestamp, String code, String description,
                      String action, List<InvalidEntry> invalid) {
        this(result, msgId, numbers, pointsCharged, balanceAfter, unixTimestamp, code, description,
                action, invalid, null);
    }

    public SendResult(String result, String msgId, Integer numbers, Double pointsCharged,
                      Double balanceAfter, Long unixTimestamp, String code, String description,
                      String action, List<InvalidEntry> invalid, List<BatchError> errors) {
        this(result, msgId, numbers, pointsCharged, balanceAfter, unixTimestamp, code, description,
                action, invalid, errors, null);
    }

    public SendResult(String result, String msgId, Integer numbers, Double pointsCharged,
                      Double balanceAfter, Long unixTimestamp, String code, String description,
                      String action, List<InvalidEntry> invalid, List<BatchError> errors,
                      List<String> blockedNumbers) {
        this.blockedNumbers = blockedNumbers == null ? Collections.emptyList() : Collections.unmodifiableList(blockedNumbers);
        this.errors = errors == null ? Collections.emptyList() : Collections.unmodifiableList(errors);
        this.result = result;
        this.msgId = msgId;
        this.numbers = numbers;
        this.pointsCharged = pointsCharged;
        this.balanceAfter = balanceAfter;
        this.unixTimestamp = unixTimestamp;
        this.code = code;
        this.description = description;
        this.action = action;
        this.invalid = invalid == null ? Collections.emptyList() : Collections.unmodifiableList(invalid);
        this.alreadySent = false;
    }

    private SendResult(SendResult first, List<InvalidEntry> invalid) {
        this.result = first.result;
        this.msgId = first.msgId;
        this.numbers = first.numbers;
        this.pointsCharged = first.pointsCharged;
        this.balanceAfter = first.balanceAfter;
        this.unixTimestamp = first.unixTimestamp;
        this.code = first.code;
        this.description = first.description;
        this.action = first.action;
        this.invalid = invalid == null ? Collections.emptyList() : Collections.unmodifiableList(invalid);
        this.alreadySent = "OK".equals(first.result);
        this.errors = first.errors;
        this.blockedNumbers = first.blockedNumbers;
    }

    /** Failed batches of a send to more than 200 numbers (batch 1 is the first 200); empty otherwise. */
    public List<BatchError> getErrors() { return errors; }

    /** Numbers of an OK answer that got no SMS and cost nothing: their owners block it. Empty when none. */
    public List<String> getBlockedNumbers() { return blockedNumbers; }

    /** The first result again, for a repeated client reference. */
    SendResult repeated(List<InvalidEntry> currentInvalid) {
        return new SendResult(this, currentInvalid);
    }

    /** True when this OK is the stored result of an earlier send with the same clientRef; nothing was sent. */
    public boolean isAlreadySent() { return alreadySent; }

    public String getResult() { return result; }
    public String getMsgId() { return msgId; }
    public Integer getNumbers() { return numbers; }
    // pointsCharged Integer->Double, keep decimal credits
    public Double getPointsCharged() { return pointsCharged; }
    public Double getBalanceAfter() { return balanceAfter; }
    public Long getUnixTimestamp() { return unixTimestamp; }
    public String getCode() { return code; }
    public String getDescription() { return description; }
    public String getAction() { return action; }
    public List<InvalidEntry> getInvalid() { return invalid; }

    @Override
    public String toString() {
        return "SendResult{result='" + result + "', msgId='" + msgId + "', numbers=" + numbers +
               ", pointsCharged=" + pointsCharged + ", balanceAfter=" + balanceAfter +
               ", code='" + code + "', description='" + description + "'}";
    }
}
