package com.slotqueue.booking;

public class QuotaExceededException extends RuntimeException {
    private final String code;
    private final String plan;
    private final int limit;
    private final int used;

    public QuotaExceededException(String code, String plan, int limit, int used) {
        super("quota exceeded");
        this.code = code;
        this.plan = plan;
        this.limit = limit;
        this.used = used;
    }
    public String getCode() { return code; }
    public String getPlan() { return plan; }
    public int getLimit() { return limit; }
    public int getUsed() { return used; }
}
