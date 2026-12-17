package com.slotqueue.booking;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "processed_commands")
public class ProcessedCommand {

    @EmbeddedId
    private ProcessedCommandId id;

    @Column(name = "response_code", nullable = false)
    private Integer responseCode;

    @Column(name = "response_body", nullable = false, columnDefinition = "text")
    private String responseBody;

    public ProcessedCommandId getId() { return id; }
    public void setId(ProcessedCommandId id) { this.id = id; }
    public UUID getTenantId() { return id == null ? null : id.getTenantId(); }
    public String getIdempotencyKey() { return id == null ? null : id.getIdempotencyKey(); }
    public Integer getResponseCode() { return responseCode; }
    public void setResponseCode(Integer responseCode) { this.responseCode = responseCode; }
    public String getResponseBody() { return responseBody; }
    public void setResponseBody(String responseBody) { this.responseBody = responseBody; }
}
